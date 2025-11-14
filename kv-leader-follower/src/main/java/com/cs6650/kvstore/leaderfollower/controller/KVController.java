package com.cs6650.kvstore.leaderfollower.controller;

import com.cs6650.kvcommon.exception.*;
import com.cs6650.kvcommon.dto.*;
import com.cs6650.kvstore.leaderfollower.config.LeaderFollowerConfig;
import com.cs6650.kvstore.leaderfollower.service.LeaderKVService;
import com.cs6650.kvstore.leaderfollower.service.FollowerKVService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.HashMap;
import java.util.Map;

/**
 * REST API controller for Leader-Follower KV operations
 * Per API contract v1.1
 */
@RestController
public class KVController {

    private static final Logger logger = LoggerFactory.getLogger(KVController.class);

    @Autowired
    private LeaderFollowerConfig config;

    @Autowired(required = false)
    private LeaderKVService leaderService;

    @Autowired(required = false)
    private FollowerKVService followerService;

    /**
     * PUT /v1/kv/{key} - Write operation
     */
    @PutMapping("/v1/kv/{key}")
    public ResponseEntity<?> set(
            @PathVariable String key,
            @RequestBody SetRequest request,
            @RequestHeader(value = "X-Node-Id", required = false) String clientNodeId) {
        try {
            SetResponse response;
            if (config.isLeader()) {
                response = leaderService.set(key, request);
            } else {
                response = followerService.set(key, request);
            }
            return ResponseEntity.status(HttpStatus.CREATED).body(response);
        } catch (UnsupportedOperationException e) {
            ErrorResponse error = ErrorResponse.builder()
                    .error("WRITE_NOT_ALLOWED")
                    .message(e.getMessage())
                    .build();
            return ResponseEntity.status(HttpStatus.METHOD_NOT_ALLOWED).body(error);
        } catch (VersionMismatchException e) {
            ErrorResponse error = ErrorResponse.builder()
                    .error("VERSION_MISMATCH")
                    .message(e.getMessage())
                    .expectedVersion((long) e.getExpectedVersion())
                    .build();
            return ResponseEntity.status(HttpStatus.CONFLICT).body(error);
        } catch (Exception e) {
            logger.error("Set failed for key {}: {}", key, e.getMessage(), e);
            ErrorResponse error = ErrorResponse.builder()
                    .error("WRITE_FAILED")
                    .message(e.getMessage())
                    .build();
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(error);
        }
    }

    /**
     * GET /v1/kv/{key} - Read operation
     */
    @GetMapping("/v1/kv/{key}")
    public ResponseEntity<?> get(@PathVariable String key) {
        try {
            GetResponse response;
            if (config.isLeader()) {
                response = leaderService.get(key);
            } else {
                response = followerService.get(key);
            }
            return ResponseEntity.ok(response);
        } catch (KeyNotFoundException e) {
            ErrorResponse error = ErrorResponse.builder()
                    .error("KEY_NOT_FOUND")
                    .message("Key '" + key + "' not found")
                    .key(key)
                    .build();
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body(error);
        } catch (Exception e) {
            logger.error("Get failed for key {}: {}", key, e.getMessage(), e);
            ErrorResponse error = ErrorResponse.builder()
                    .error("READ_FAILED")
                    .message(e.getMessage())
                    .build();
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(error);
        }
    }

    /**
     * GET /v1/debug/local_read/{key} - Local read (testing only)
     */
    @GetMapping("/v1/debug/local_read/{key}")
    public ResponseEntity<?> localRead(@PathVariable String key) {
        try {
            LocalReadResponse response;
            if (config.isLeader()) {
                response = leaderService.localRead(key);
            } else {
                response = followerService.localRead(key);
            }
            return ResponseEntity.ok(response);
        } catch (KeyNotFoundException e) {
            ErrorResponse error = ErrorResponse.builder()
                    .error("KEY_NOT_FOUND")
                    .message("Key '" + key + "' not found")
                    .key(key)
                    .build();
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body(error);
        } catch (Exception e) {
            logger.error("Local read failed for key {}: {}", key, e.getMessage(), e);
            ErrorResponse error = ErrorResponse.builder()
                    .error("LOCAL_READ_FAILED")
                    .message(e.getMessage())
                    .build();
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(error);
        }
    }

    /**
     * POST /v1/internal/replicate - Internal replication endpoint (followers only)
     */
    @PostMapping("/v1/internal/replicate")
    public ResponseEntity<?> replicate(@RequestBody ReplicateRequest request) {
        if (config.isLeader()) {
            ErrorResponse error = ErrorResponse.builder()
                    .error("INVALID_TARGET")
                    .message("Leader does not accept replications")
                    .build();
            return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(error);
        }

        try {
            boolean success = followerService.applyReplica(request);
            // API contract: return 204 No Content on success
            return ResponseEntity.status(HttpStatus.NO_CONTENT).build();
        } catch (Exception e) {
            logger.error("Replication failed: {}", e.getMessage(), e);
            ErrorResponse error = ErrorResponse.builder()
                    .error("REPLICATION_FAILED")
                    .message(e.getMessage())
                    .build();
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(error);
        }
    }

    /**
     * GET /v1/health - Health check per API contract v1.1
     */
    @GetMapping("/v1/health")
    public ResponseEntity<Map<String, Object>> health() {
        Map<String, Object> status = new HashMap<>();
        status.put("status", "UP");
        status.put("nodeId", config.getNodeId());
        status.put("mode", config.getMode());
        status.put("uptimeSeconds", config.getUptimeSeconds());
        status.put("peers", config.getPeers());
        status.put("r", config.getR());
        status.put("w", config.getW());

        Map<String, Integer> delays = new HashMap<>();
        delays.put("leaderToFollowerMs", config.getDelayLeaderToFollower());
        delays.put("followerUpdateMs", config.getDelayFollowerUpdate());
        delays.put("followerReadMs", config.getDelayFollowerRead());
        status.put("delays", delays);

        return ResponseEntity.ok(status);
    }
}