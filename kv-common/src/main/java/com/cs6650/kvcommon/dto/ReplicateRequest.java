package com.cs6650.kvcommon.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

/**
 * Body for POST /v1/internal/replicate
 * Carries an explicit version to be applied by the receiver if incomingVersion > current.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public class ReplicateRequest {
    @NotBlank @JsonProperty("key")     private String key;
    @NotNull  @JsonProperty("value")   private String value;
    @Min(0)   @JsonProperty("version") private long version;
    @JsonProperty("originId") private String originId; // optional

    public ReplicateRequest() {}
    public ReplicateRequest(String key, String value, long version, String originId) {
        this.key = key; this.value = value; this.version = version; this.originId = originId;
    }
    public String getKey() { return key; }
    public String getValue() { return value; }
    public long getVersion() { return version; }
    public String getOriginId() { return originId; }
    public void setKey(String key) { this.key = key; }
    public void setValue(String value) { this.value = value; }
    public void setVersion(long version) { this.version = version; }
    public void setOriginId(String originId) { this.originId = originId; }
}
