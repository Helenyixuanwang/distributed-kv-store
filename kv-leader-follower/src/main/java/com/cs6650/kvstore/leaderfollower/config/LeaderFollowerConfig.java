package com.cs6650.kvstore.leaderfollower.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;
import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import java.util.ArrayList;
import java.util.List;

@Configuration
@ConfigurationProperties(prefix = "kv")
public class LeaderFollowerConfig {

    private static final Logger logger = LoggerFactory.getLogger(LeaderFollowerConfig.class);

    private String mode = "LF";
    private String nodeId = "node-1";
    private int port = 8080;
    private NodeRole role = NodeRole.LEADER;

    private int r = 1;
    private int w = 5;
    private int n = 5;

    private List<String> peers = new ArrayList<>();
    private String leaderUrl;

    private int delayLeaderToFollower = 200;
    private int delayFollowerUpdate = 100;
    private int delayFollowerRead = 50;

    private long startTimeMillis = System.currentTimeMillis();

    public enum NodeRole {
        LEADER, FOLLOWER
    }

    @PostConstruct
    public void init() {
        logger.info("=== KV Store Configuration ===");
        logger.info("Mode: {}", mode);
        logger.info("Node ID: {}", nodeId);
        logger.info("Role: {}", role);
        logger.info("Port: {}", port);
        logger.info("R: {}, W: {}, N: {}", r, w, n);
        logger.info("Peers: {}", peers);
        logger.info("Leader URL: {}", leaderUrl);
        logger.info("==============================");

        // Use loose validation for development/testing
        validateLoose();
    }

    public void validateLoose() {
        // Just warnings, no exceptions
        if (nodeId == null || nodeId.isEmpty()) {
            logger.warn("NODE_ID not configured, using default: {}", nodeId);
        }

        if (!"LF".equals(mode) && !"LL".equals(mode)) {
            logger.warn("MODE should be LF or LL, current: {}", mode);
        }

        if ("LF".equals(mode)) {
            // Warn about quorum but don't fail
            if (r + w <= n) {
                logger.warn("Quorum WARNING: R({}) + W({}) should be > N({}) for strong consistency", r, w, n);
                logger.warn("Running in relaxed mode for testing/development");
            }

            if (isLeader() && (peers == null || peers.isEmpty())) {
                logger.warn("Leader has no peers configured. Running in STANDALONE mode.");
                logger.warn("Write quorum will be adjusted to W=1 automatically.");
            }

            if (isFollower() && (leaderUrl == null || leaderUrl.isEmpty())) {
                logger.warn("Follower has no leader URL configured.");
            }
        }
    }

    // Strict validation (optional, not used by default)
    public void validateStrict() {
        if (nodeId == null || nodeId.isEmpty()) {
            throw new IllegalStateException("NODE_ID must be configured");
        }

        if (!"LF".equals(mode) && !"LL".equals(mode)) {
            throw new IllegalStateException("MODE must be LF or LL");
        }

        if ("LF".equals(mode)) {
            if (r + w <= n) {
                throw new IllegalStateException(
                        String.format("Invalid quorum: R(%d) + W(%d) must be > N(%d)", r, w, n)
                );
            }

            if (isLeader() && (peers == null || peers.isEmpty())) {
                throw new IllegalStateException("Leader must have peers configured");
            }

            if (isFollower() && leaderUrl == null) {
                throw new IllegalStateException("Follower must have leader URL configured");
            }
        }
    }

    public long getUptimeSeconds() {
        return (System.currentTimeMillis() - startTimeMillis) / 1000;
    }

    // Getters and setters
    public String getMode() { return mode; }
    public void setMode(String mode) { this.mode = mode; }

    public String getNodeId() { return nodeId; }
    public void setNodeId(String nodeId) { this.nodeId = nodeId; }

    public int getPort() { return port; }
    public void setPort(int port) { this.port = port; }

    public NodeRole getRole() { return role; }
    public void setRole(NodeRole role) { this.role = role; }
    public void setRole(String roleStr) {
        this.role = NodeRole.valueOf(roleStr.toUpperCase());
    }

    public int getR() { return r; }
    public void setR(int r) { this.r = r; }

    public int getW() { return w; }
    public void setW(int w) { this.w = w; }

    public int getN() { return n; }
    public void setN(int n) { this.n = n; }

    public List<String> getPeers() { return peers; }
    public void setPeers(List<String> peers) { this.peers = peers; }
    public void setPeers(String peersStr) {
        if (peersStr != null && !peersStr.isEmpty()) {
            this.peers = List.of(peersStr.split(","));
        }
    }

    public String getLeaderUrl() { return leaderUrl; }
    public void setLeaderUrl(String leaderUrl) { this.leaderUrl = leaderUrl; }

    public int getDelayLeaderToFollower() { return delayLeaderToFollower; }
    public void setDelayLeaderToFollower(int delayLeaderToFollower) {
        this.delayLeaderToFollower = delayLeaderToFollower;
    }

    public int getDelayFollowerUpdate() { return delayFollowerUpdate; }
    public void setDelayFollowerUpdate(int delayFollowerUpdate) {
        this.delayFollowerUpdate = delayFollowerUpdate;
    }

    public int getDelayFollowerRead() { return delayFollowerRead; }
    public void setDelayFollowerRead(int delayFollowerRead) {
        this.delayFollowerRead = delayFollowerRead; }

    public boolean isLeader() { return role == NodeRole.LEADER; }
    public boolean isFollower() { return role == NodeRole.FOLLOWER; }

    public List<String> getFollowerUrls() { return peers; }
}