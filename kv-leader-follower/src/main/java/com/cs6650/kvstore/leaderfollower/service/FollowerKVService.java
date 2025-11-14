package com.cs6650.kvstore.leaderfollower.service;

import com.cs6650.kvcommon.exception.*;
import com.cs6650.kvcommon.dto.*;
import com.cs6650.kvstore.leaderfollower.config.LeaderFollowerConfig;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Follower node service for LF mode
 * Accepts replication from leader and serves reads with delay
 */
@Service
@ConditionalOnProperty(name = "kv.role", havingValue = "FOLLOWER")
public class FollowerKVService {

    private static final Logger logger = LoggerFactory.getLogger(FollowerKVService.class);

    // In-memory storage
    private final Map<String, VersionedValue> storage = new ConcurrentHashMap<>();

    @Autowired
    private LeaderFollowerConfig config;

    /**
     * PUT - Followers reject direct writes
     */
    public SetResponse set(String key, SetRequest request) {
        throw new UnsupportedOperationException(
                "Followers cannot accept direct writes. Send to leader: " + config.getLeaderUrl()
        );
    }

    /**
     * GET - Serve read with 50ms delay
     */
    public GetResponse get(String key) {
        try {
            // CRITICAL: 50ms delay for follower reads
            Thread.sleep(config.getDelayFollowerRead());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            logger.warn("Read delay interrupted", e);
        }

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

    /**
     * GET /v1/debug/local_read/{key} - Local read without delay
     */
    public LocalReadResponse localRead(String key) {
        VersionedValue vv = storage.get(key);

        if (vv == null) {
            return new LocalReadResponse(key, null, null, config.getNodeId());
        }

        return new LocalReadResponse(key, vv.value, vv.version, config.getNodeId());
    }

    /**
     * POST /v1/internal/replicate - Apply replica from leader
     */
    public boolean applyReplica(ReplicateRequest req) {
        try {
            // CRITICAL: 100ms delay when receiving update
            Thread.sleep(config.getDelayFollowerUpdate());

            // Version-based conflict resolution
            VersionedValue existing = storage.get(req.getKey());

            if (existing == null || req.getVersion() > existing.version) {
                VersionedValue vv = new VersionedValue(
                        req.getValue(),
                        req.getVersion(),
                        System.currentTimeMillis(),
                        req.getOriginId()
                );
                storage.put(req.getKey(), vv);
                logger.info("Replica applied: {}={} v{} from {}",
                        req.getKey(), req.getValue(), req.getVersion(), req.getOriginId());
                return true;
            } else {
                logger.warn("Replica rejected: {}={} v{} (current v{})",
                        req.getKey(), req.getValue(), req.getVersion(), existing.version);
                return false;
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            logger.error("Replication interrupted", e);
            return false;
        }
    }

    /**
     * Internal versioned value storage
     */
    private static class VersionedValue {
        final String value;
        final long version;
        final long timestamp;
        final String originId;

        VersionedValue(String value, long version, long timestamp, String originId) {
            this.value = value;
            this.version = version;
            this.timestamp = timestamp;
            this.originId = originId;
        }
    }
}