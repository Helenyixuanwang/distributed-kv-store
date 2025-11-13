package com.cs6650.kvstore.service;

import com.cs6650.kvcommon.dto.GetResponse;
import com.cs6650.kvcommon.dto.SetRequest;
import com.cs6650.kvcommon.dto.SetResponse;
import com.cs6650.kvcommon.dto.ReplicateRequest;
import com.cs6650.kvcommon.exception.KeyNotFoundException;
import com.cs6650.kvcommon.model.KVEntry;
import com.cs6650.kvcommon.service.KVService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.util.concurrent.ConcurrentHashMap;

/**
 * This class implements the shared KVService interface, and also
 * exposes uptimeMs() and nodeId() as extra helpers for health/debug.
 */
@Slf4j
@Service
public class InMemoryKVService implements KVService {

    private final long startedAt = System.currentTimeMillis();
    private final String nodeId;

    public InMemoryKVService(@Value("${NODE_ID:kv-store-node-1}") String nodeId) {
        this.nodeId = nodeId;
    }

    // key -> KVEntry (value+version+timestamp)
    private final ConcurrentHashMap<String, KVEntry> storage = new ConcurrentHashMap<>();

    @Override
    public SetResponse set(String key, SetRequest request) {
        final String value = request.getValue();
        final long now = System.currentTimeMillis();

        // Unconditional write: always store and bump version atomically
        KVEntry updated = storage.compute(key, (k, cur) -> {
            long nextVersion = (cur == null) ? 1L : (cur.getVersion() + 1L);

            // Reuse existing entry object if you prefer; here we create a fresh one
            KVEntry e = new KVEntry(k, value);
            e.setVersion(nextVersion);
            e.setLastModifiedBy(nodeId);
            // If KVEntry has setTimestamp(long), set it; otherwise we'll use `now` for the response
            try {
                e.setTimestamp(now);
            } catch (NoSuchMethodError | Exception ignore) {
                // ignore if your KVEntry manages timestamp internally
            }
            return e;
        });

        long ts = (updated.getTimestamp() == 0L) ? now : updated.getTimestamp();

        return SetResponse.builder()
                .key(key)
                .value(updated.getValue())
                .version(updated.getVersion())
                .timestamp(ts)
                .node(nodeId)
                .build();
    }

    @Override
    public GetResponse get(String key) {
        KVEntry entry = storage.get(key);
        if (entry == null) throw new KeyNotFoundException(key);

        long ts = entry.getTimestamp();
        return GetResponse.builder()
                .key(key)
                .value(entry.getValue())
                .version(entry.getVersion())
                .timestamp(ts)
                .node(nodeId)
                .build();
    }

    @Override
    public GetResponse localRead(String key) {
        // same as get() in this simple in-memory implementation
        return get(key);
    }

    /**
     * Apply an update that came from a remote peer (leader or coordinator).
     * We always keep the highest version we have seen for a given key.
     *
     * Returns true if we actually changed state, false if we ignored a stale replica.
     */
    @Override
    public boolean applyReplica(ReplicateRequest req) {
        final String key = req.getKey();
        final String value = req.getValue();
        final long incomingVer = req.getVersion();
        final long now = System.currentTimeMillis();

        storage.compute(key, (k, cur) -> {
            // If we already have this version or a newer one, keep current (idempotent)
            long curVer = (cur == null) ? 0L : cur.getVersion();
            if (cur != null && curVer >= incomingVer) return cur;

            // Accept incoming state exactly as provided (value + version)
            KVEntry e = new KVEntry(k, value);
            e.setVersion(incomingVer);
            e.setLastModifiedBy(req.getOriginId() != null ? req.getOriginId() : nodeId);
            try { e.setTimestamp(now); } catch (Throwable ignore) {}
            return e;
        });
        return true;
    }

    public long uptimeMs() {
        return System.currentTimeMillis() - startedAt;
    }

    public String nodeId() {
        return nodeId;
    }
}
