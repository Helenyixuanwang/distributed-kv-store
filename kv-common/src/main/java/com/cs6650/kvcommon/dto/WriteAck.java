package com.cs6650.kvcommon.dto;

import com.fasterxml.jackson.annotation.JsonProperty;

/** Spec-compliant response for PUT /v1/kv/{key} */
public class WriteAck {
    @JsonProperty("version")
    private long version;

    public WriteAck() {}
    public WriteAck(long version) { this.version = version; }
    public long getVersion() { return version; }
    public void setVersion(long version) { this.version = version; }
}
