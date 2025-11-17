package com.cs6650.kvstore.leaderfollower.service;

import com.cs6650.kvcommon.exception.*;
import com.cs6650.kvcommon.dto.*;
import com.cs6650.kvstore.leaderfollower.config.LeaderFollowerConfig;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.*;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;

import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Leader node service for LF mode
 * Handles writes and coordinates replication per SPEC
 */
@Service
@ConditionalOnProperty(name = "kv.role", havingValue = "LEADER")
public class LeaderKVService {

    private static final Logger logger = LoggerFactory.getLogger(LeaderKVService.class);

    // In-memory storage
    private final Map<String, VersionedValue> storage = new ConcurrentHashMap<>();
    private final AtomicLong versionCounter = new AtomicLong(0);

    @Autowired
    private LeaderFollowerConfig config;

    @Autowired
    private RestTemplate restTemplate;

    private final ExecutorService replicationExecutor = Executors.newFixedThreadPool(100);

    /**
     * PUT /v1/kv/{key} - Write with W quorum
     *
     * SPEC Requirements:
     * - W=5, R=1: Wait for all 5 nodes (leader + 4 followers) before responding
     * - W=1, R=5: Respond immediately after leader write, but still replicate async
     * - W=3, R=3: Wait for 3 nodes total before responding
     */
    public SetResponse set(String key, SetRequest request) {
        if (key == null || key.isEmpty()) {
            throw new IllegalArgumentException("Key cannot be empty");
        }

        // Handle conditional write (if version provided)
        if (request.getVersion() != null) {
            VersionedValue existing = storage.get(key);
            if (existing != null && existing.version != request.getVersion()) {
                throw new VersionMismatchException(request.getVersion().intValue());
            }
        }

        // Generate new version
        long version = versionCounter.incrementAndGet();
        String value = request.getValue();
        long timestamp = System.currentTimeMillis();

        // Store locally (counts as 1 write)
        VersionedValue vv = new VersionedValue(value, version, timestamp, config.getNodeId());
        storage.put(key, vv);
        logger.info("Leader stored {}={} v{}", key, value, version);

        // Calculate W (write quorum)
        int W = config.getW();
        int requiredFollowerAcks = W - 1; // -1 because leader already wrote

        List<String> followerUrls = config.getFollowerUrls();

        // Handle no followers case
        if (followerUrls == null || followerUrls.isEmpty()) {
            logger.warn("No followers configured. Write quorum adjusted to W=1.");
            return SetResponse.builder().version(version).build();
        }

        // CRITICAL: ALWAYS replicate to followers, regardless of W
        // The difference is whether we WAIT for them or not
        if (requiredFollowerAcks > 0) {
            // W > 1: Wait for follower acknowledgments
            logger.info("W={}: Waiting for {} follower acks before responding", W, requiredFollowerAcks);
            int successCount = replicateToFollowersSync(key, value, version, timestamp, requiredFollowerAcks);

            if (successCount < requiredFollowerAcks) {
                logger.error("Write quorum failed. Required: {}, Got: {}", requiredFollowerAcks, successCount);
                throw new RuntimeException("Write quorum not achieved: need " + requiredFollowerAcks +
                        " follower acks, got " + successCount);
            }
            logger.info("Write quorum achieved: W={}, acks={}", W, successCount + 1);
        } else {
            // W = 1: Replicate asynchronously, don't wait
            logger.info("W=1: Responding immediately, replicating to followers asynchronously");
            replicateToFollowersAsync(key, value, version, timestamp);
        }

        return SetResponse.builder()
                .version(version)
                .build();
    }

    /**
     * GET /v1/kv/{key} - Read with R quorum
     *
     * SPEC Requirements:
     * - W=5, R=1: Read from leader only
     * - W=1, R=5: Read from all 5 nodes, return most recent
     * - W=3, R=3: Read from 3 nodes, return most recent
     */
    public GetResponse get(String key) {
        int readQuorum = config.getR();

        // R=1: return leader's value directly (no coordination)
        if (readQuorum == 1) {
            VersionedValue vv = storage.get(key);
            if (vv == null) {
                throw new KeyNotFoundException(key);
            }
            return GetResponse.builder()
                    .key(key)
                    .value(vv.value)
                    .version(vv.version)
                    .timestamp(vv.timestamp)
                    .node(config.getNodeId())
                    .build();
        }

        // R>1: read from multiple nodes, return highest version
        logger.info("R={}: Reading from multiple nodes", readQuorum);
        List<GetResponse> responses = readFromMultipleNodes(key, readQuorum);

        if (responses.size() < readQuorum) {
            logger.error("Read quorum failed. Required: {}, Got: {}", readQuorum, responses.size());
            throw new RuntimeException("Read quorum not achieved: need " + readQuorum +
                    " responses, got " + responses.size());
        }

        // Return the response with highest version
        return responses.stream()
                .max(Comparator.comparingLong(GetResponse::getVersion))
                .orElseThrow(() -> new KeyNotFoundException(key));
    }

    /**
     * GET /v1/debug/local_read/{key} - Local read without quorum
     */
    public LocalReadResponse localRead(String key) {
        VersionedValue vv = storage.get(key);

        if (vv == null) {
            return new LocalReadResponse(key, null, null, config.getNodeId());
        }

        return new LocalReadResponse(key, vv.value, vv.version, config.getNodeId());
    }

    /**
     * Synchronous replication - Wait for required number of acks
     * Used for W > 1
     */
    private int replicateToFollowersSync(String key, String value, long version,
                                         long timestamp, int requiredAcks) {
        List<String> followerUrls = config.getFollowerUrls();
        CountDownLatch latch = new CountDownLatch(Math.min(requiredAcks, followerUrls.size()));
        AtomicLong successCount = new AtomicLong(0);

        ReplicateRequest req = new ReplicateRequest(key, value, version, config.getNodeId());

        for (String followerUrl : followerUrls) {
            replicationExecutor.submit(() -> {
                try {
                    String url = followerUrl + "/v1/internal/replicate";
                    HttpHeaders headers = new HttpHeaders();
                    headers.setContentType(MediaType.APPLICATION_JSON);
                    HttpEntity<ReplicateRequest> entity = new HttpEntity<>(req, headers);

                    // Send message FIRST
                    ResponseEntity<Void> response = restTemplate.exchange(
                            url, HttpMethod.POST, entity, Void.class);

                    // SPEC: 200ms delay AFTER sending to each follower
                    Thread.sleep(config.getDelayLeaderToFollower());

                    if (response.getStatusCode() == HttpStatus.NO_CONTENT) {
                        successCount.incrementAndGet();
                        logger.info("Replicated to {} successfully", followerUrl);
                    }
                } catch (Exception e) {
                    logger.error("Replication to {} failed: {}", followerUrl, e.getMessage());
                } finally {
                    latch.countDown();
                }
            });
        }

        try {
            latch.await(10, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            logger.error("Replication interrupted", e);
        }

        return (int) successCount.get();
    }

    /**
     * Asynchronous replication - Fire and forget
     * Used for W = 1
     */
    private void replicateToFollowersAsync(String key, String value, long version, long timestamp) {
        List<String> followerUrls = config.getFollowerUrls();
        ReplicateRequest req = new ReplicateRequest(key, value, version, config.getNodeId());

        for (String followerUrl : followerUrls) {
            // Fire and forget - don't wait for response
            replicationExecutor.submit(() -> {
                try {
                    String url = followerUrl + "/v1/internal/replicate";
                    HttpHeaders headers = new HttpHeaders();
                    headers.setContentType(MediaType.APPLICATION_JSON);
                    HttpEntity<ReplicateRequest> entity = new HttpEntity<>(req, headers);

                    // Send message
                    ResponseEntity<Void> response = restTemplate.exchange(
                            url, HttpMethod.POST, entity, Void.class);

                    // SPEC: 200ms delay after sending
                    Thread.sleep(config.getDelayLeaderToFollower());

                    if (response.getStatusCode() == HttpStatus.NO_CONTENT) {
                        logger.info("Async replicated to {} successfully", followerUrl);
                    }
                } catch (Exception e) {
                    logger.warn("Async replication to {} failed: {}", followerUrl, e.getMessage());
                    // Don't propagate error - this is fire-and-forget
                }
            });
        }

        logger.info("Async replication initiated to {} followers", followerUrls.size());
    }

    /**
     * Read from multiple nodes for R > 1
     * SPEC: Fetch from every node and return most recent version
     */
    private List<GetResponse> readFromMultipleNodes(String key, int readQuorum) {
        List<GetResponse> responses = Collections.synchronizedList(new ArrayList<>());
        List<String> followerUrls = config.getFollowerUrls();

        // Query ALL nodes (leader + all followers), not just readQuorum
        int totalNodes = 1 + followerUrls.size();  // leader + followers
        CountDownLatch latch = new CountDownLatch(totalNodes);

        // Read from leader first
        try {
            VersionedValue vv = storage.get(key);
            if (vv != null) {
                GetResponse response = GetResponse.builder()
                        .key(key)
                        .value(vv.value)
                        .version(vv.version)
                        .timestamp(vv.timestamp)
                        .node(config.getNodeId())
                        .build();
                responses.add(response);
                logger.info("Leader read: v{}", vv.version);
            } else {
                logger.warn("Leader has no value for key: {}", key);
            }
        } catch (Exception e) {
            logger.error("Leader read failed: {}", e.getMessage());
        } finally {
            latch.countDown();
        }

        // Read from ALL followers (not just readQuorum - 1)
        for (String followerUrl : followerUrls) {
            replicationExecutor.submit(() -> {
                try {
                    String url = followerUrl + "/v1/kv/" + key;
                    ResponseEntity<GetResponse> resp = restTemplate.getForEntity(
                            url, GetResponse.class);

                    if (resp.getStatusCode() == HttpStatus.OK && resp.getBody() != null) {
                        responses.add(resp.getBody());
                        logger.info("Follower {} read: v{}", followerUrl, resp.getBody().getVersion());
                    }
                } catch (Exception e) {
                    // Node doesn't have the key or error - this is OK for W=1
                    logger.warn("Read from {} failed or key not found: {}", followerUrl, e.getMessage());
                } finally {
                    latch.countDown();
                }
            });
        }

        try {
            latch.await(5, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            logger.error("Read quorum interrupted", e);
        }

        logger.info("Read: queried {} nodes, got {} responses with data (R={})",
                totalNodes, responses.size(), readQuorum);

        // SPEC: Return most recent version from whatever we got
        // Only fail if NO responses at all (true key not found)
        if (responses.isEmpty()) {
            throw new KeyNotFoundException(key);
        }

        return responses;
    }

    /**
     * Internal versioned value storage
     */
    private static class VersionedValue {
        final String value;
        final long version;
        final long timestamp;
        final String nodeId;

        VersionedValue(String value, long version, long timestamp, String nodeId) {
            this.value = value;
            this.version = version;
            this.timestamp = timestamp;
            this.nodeId = nodeId;
        }
    }
}
