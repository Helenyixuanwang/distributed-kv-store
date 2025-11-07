package com.cs6650.kvcommon.service;

import com.cs6650.kvcommon.dto.GetResponse;
import com.cs6650.kvcommon.dto.SetResponse;
import com.cs6650.kvcommon.dto.SetRequest;
import com.cs6650.kvcommon.dto.ReplicateRequest;

public interface KVService {
    /**
     * Set a key-value pair for the given key (PUT /v1/kv/{key}).
     * If SetRequest.version is null -> unconditional set; else conditional set.
     */
    SetResponse set(String key, SetRequest request);

    /** Get value by key (GET /v1/kv/{key}). */
    GetResponse get(String key);

    /** Local read - no coordination (GET /v1/debug/local_read/{key}). */
    GetResponse localRead(String key);

    /** Apply a replicated write (idempotent). Returns true if state changed. */
    boolean applyReplica(ReplicateRequest req);
}

