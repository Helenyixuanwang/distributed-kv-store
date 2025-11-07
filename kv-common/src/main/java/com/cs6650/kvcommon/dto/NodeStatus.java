package com.cs6650.kvcommon.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.List;

/**
 * Response for GET /v1/health
 * Echoes run-time mode/config so experiments are reproducible.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public class NodeStatus {
    @JsonProperty("status")  private String status;     // "UP" / "DOWN"
    @JsonProperty("nodeId")  private String nodeId;
    @JsonProperty("mode")    private String mode;       // "BASE" now; later "LF"/"LL"
    @JsonProperty("uptimeMs") private long uptimeMs;
    @JsonProperty("peers")   private List<String> peers;

    public NodeStatus() {}
    public NodeStatus(String status, String nodeId, String mode, long uptimeMs, List<String> peers) {
        this.status = status; this.nodeId = nodeId; this.mode = mode; this.uptimeMs = uptimeMs; this.peers = peers;
    }
    public String getStatus() { return status; }
    public String getNodeId() { return nodeId; }
    public String getMode() { return mode; }
    public long getUptimeMs() { return uptimeMs; }
    public List<String> getPeers() { return peers; }
    public void setStatus(String status) { this.status = status; }
    public void setNodeId(String nodeId) { this.nodeId = nodeId; }
    public void setMode(String mode) { this.mode = mode; }
    public void setUptimeMs(long uptimeMs) { this.uptimeMs = uptimeMs; }
    public void setPeers(List<String> peers) { this.peers = peers; }
}