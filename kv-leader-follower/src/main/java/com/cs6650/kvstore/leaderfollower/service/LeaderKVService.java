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
 * Handles writes and coordinates replication per API contract v1.1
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

    private final ExecutorService replicationExecutor = Executors.newFixedThreadPool(10);

    /**
     * PUT /v1/kv/{key} - Write with W quorum
     */
    public SetResponse set(String key, SetRequest request) {
        if (key == null || key.isEmpty()) {
            throw new IllegalArgumentException("Key cannot be empty");
        }

        // Handle conditional write (if version provided)
        if (request.getVersion() != null) {
            VersionedValue existing = storage.get(key);
            if (existing != null && existing.version != request.getVersion()) {
                // VersionMismatchException only takes expectedVersion (int)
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

        // Calculate required follower acks (W - 1)
        int requiredAcks = config.getW() - 1;

        if (requiredAcks > 0) {
            List<String> followerUrls = config.getFollowerUrls();
            if (followerUrls == null || followerUrls.isEmpty()) {
                logger.warn("No followers configured. Write quorum adjusted to W=1.");
            } else {
                int successCount = replicateToFollowers(key, value, version, timestamp, requiredAcks);

                if (successCount < requiredAcks) {
                    logger.error("Write quorum failed. Required: {}, Got: {}", requiredAcks, successCount);
                    throw new RuntimeException("Write quorum not achieved");
                }
            }
        }

        return SetResponse.builder()
                .version(version)
                .build();
    }

    /**
     * GET /v1/kv/{key} - Read with R quorum
     */
    public GetResponse get(String key) {
        int readQuorum = config.getR();

        // R=1: return leader's value directly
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
        List<GetResponse> responses = readFromMultipleNodes(key, readQuorum);

        if (responses.size() < readQuorum) {
            throw new RuntimeException("Read quorum not achieved");
        }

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
            // Use 4-argument constructor
            return new LocalReadResponse(key, null, null, config.getNodeId());
        }

        // Use 4-argument constructor
        return new LocalReadResponse(key, vv.value, vv.version, config.getNodeId());
    }

    /**
     * Replicate to followers with delays per API contract
     */
    private int replicateToFollowers(String key, String value, long version,
            long timestamp, int requiredAcks) {
        List<String> followerUrls = config.getFollowerUrls();
        CountDownLatch latch = new CountDownLatch(Math.min(requiredAcks, followerUrls.size()));
        AtomicLong successCount = new AtomicLong(0);

        // Use 4-argument constructor
        ReplicateRequest req = new ReplicateRequest(key, value, version, config.getNodeId());

        for (String followerUrl : followerUrls) {
            replicationExecutor.submit(() -> {
                try {
                    // CRITICAL: 200ms delay after sending (per API contract)
                    Thread.sleep(config.getDelayLeaderToFollower());

                    String url = followerUrl + "/v1/internal/replicate";
                    HttpHeaders headers = new HttpHeaders();
                    headers.setContentType(MediaType.APPLICATION_JSON);
                    HttpEntity<ReplicateRequest> entity = new HttpEntity<>(req, headers);

                    ResponseEntity<Void> response = restTemplate.exchange(
                            url, HttpMethod.POST, entity, Void.class);

                    // API contract: 204 No Content on success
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
     * Read from multiple nodes for R>1
     */
    private List<GetResponse> readFromMultipleNodes(String key, int readQuorum) {
        List<GetResponse> responses = Collections.synchronizedList(new ArrayList<>());
        CountDownLatch latch = new CountDownLatch(readQuorum);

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
            }
            latch.countDown();
        } catch (Exception e) {
            latch.countDown();
        }

        // Read from followers
        List<String> followerUrls = config.getFollowerUrls();
        for (String followerUrl : followerUrls) {
            if (responses.size() >= readQuorum) break;

            replicationExecutor.submit(() -> {
                try {
                    String url = followerUrl + "/v1/debug/local_read/" + key;
                    ResponseEntity<LocalReadResponse> resp = restTemplate.getForEntity(
                            url, LocalReadResponse.class);

                    if (resp.getStatusCode() == HttpStatus.OK &&
                            resp.getBody() != null &&
                            resp.getBody().getValue() != null) {
                        LocalReadResponse lrr = resp.getBody();
                        GetResponse getResp = GetResponse.builder()
                                .key(lrr.getKey())
                                .value(lrr.getValue())
                                .version(lrr.getVersion())
                                .timestamp(System.currentTimeMillis())
                                .node(lrr.getNodeId())
                                .build();
                        responses.add(getResp);
                    }
                } catch (Exception e) {
                    logger.error("Read from {} failed: {}", followerUrl, e.getMessage());
                } finally {
                    latch.countDown();
                }
            });
        }

        try {
            latch.await(5, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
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