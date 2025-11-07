package com.cs6650.kvcommon.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;

/** Spec-compliant response for GET /v1/debug/local_read/{key} */
@JsonInclude(JsonInclude.Include.NON_NULL)
public class LocalReadResponse {
    @JsonProperty("key")     private String key;
    @JsonProperty("value")   private String value;   // nullable if missing
    @JsonProperty("version") private Long version;   // nullable if missing
    @JsonProperty("nodeId")  private String nodeId;  // field name per spec

    public LocalReadResponse() {}
    public LocalReadResponse(String key, String value, Long version, String nodeId) {
        this.key = key; this.value = value; this.version = version; this.nodeId = nodeId;
    }
    public String getKey() { return key; }
    public String getValue() { return value; }
    public Long getVersion() { return version; }
    public String getNodeId() { return nodeId; }
    public void setKey(String key) { this.key = key; }
    public void setValue(String value) { this.value = value; }
    public void setVersion(Long version) { this.version = version; }
    public void setNodeId(String nodeId) { this.nodeId = nodeId; }
}
