package com.cs6650.kvstore.controller;

import com.cs6650.kvcommon.dto.*;
import com.cs6650.kvcommon.exception.KeyNotFoundException;
import com.cs6650.kvcommon.service.KVService;
import com.cs6650.kvcommon.dto.ReplicateRequest;
import com.cs6650.kvcommon.dto.NodeStatus;

import com.cs6650.kvstore.service.InMemoryKVService;
import jakarta.validation.ConstraintViolationException;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.*;

@Slf4j
@RestController
@RequiredArgsConstructor
public class KVController {

    private final KVService kvService;

    @Value("${NODE_ID:kv-store-node-1}")
    private String nodeId;

    // Context path is /v1 via application.properties, so method-level paths start at /...

    // PUT /v1/kv/{key}  — return version only (WriteAck)
    @PutMapping("/kv/{key}")
    public ResponseEntity<WriteAck> set(@PathVariable String key,
                                        @Valid @RequestBody SetRequest request) {
        var resp = kvService.set(key, request); // your existing SetResponse
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(new WriteAck(resp.getVersion())); // SPEC: version only
    }

    // GET /v1/kv/{key} — your existing GetResponse is fine
    @GetMapping("/kv/{key}")
    public ResponseEntity<GetResponse> get(@PathVariable String key) {
        return ResponseEntity.ok(kvService.get(key));
    }

    // GET /v1/debug/local_read/{key} — SPEC: LocalReadResponse with nodeId
    @GetMapping("/debug/local_read/{key}")
    public ResponseEntity<LocalReadResponse> localRead(@PathVariable String key) {
        var r = kvService.localRead(key); // returns your GetResponse (key/value/version/node/timestamp)
        var out = new LocalReadResponse(
                r.getKey(),
                r.getValue(),
                r.getVersion(),
                nodeId // field name `nodeId` per spec
        );
        return ResponseEntity.ok(out);
    }

    // POST /v1/internal/replicate  -> 204 No Content
    @PostMapping("/internal/replicate")
    public ResponseEntity<Void> replicate(@RequestBody @Valid ReplicateRequest req) {
        kvService.applyReplica(req);
        return ResponseEntity.noContent().build(); // 204
    }

    // GET /v1/health
    @GetMapping("/health")
    public ResponseEntity<NodeStatus> health() {
        // If you added helper methods on the service:
        long uptime = (kvService instanceof InMemoryKVService s) ? s.uptimeMs() : 0L;
        String nodeId = (kvService instanceof InMemoryKVService s2) ? s2.nodeId() : "kv-store-node-1";

        NodeStatus status = new NodeStatus(
                "UP",
                nodeId,
                "BASE",          // later: "LF" or "LL"
                uptime,
                null             // peers list (optional for now)
        );
        return ResponseEntity.ok(status);
    }

    /* ---------------- Exception Handlers ---------------- */

    @ExceptionHandler(KeyNotFoundException.class)
    public ResponseEntity<ErrorResponse> handleNotFound(KeyNotFoundException ex) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND)
                .body(ErrorResponse.builder()
                        .error("NotFound")
                        .code("KEY_NOT_FOUND")      // optional
                        .key(ex.getKey())           // optional
                        .message("Key not found")
                        .build());
    }

    @ExceptionHandler({
            MethodArgumentNotValidException.class,
            HttpMessageNotReadableException.class,
            ConstraintViolationException.class
    })
    public ResponseEntity<ErrorResponse> handleBadRequest(Exception ex) {
        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                .body(ErrorResponse.builder()
                        .error("BadRequest")
                        .code("BAD_REQUEST")        // optional
                        .message("Invalid request body")
                        .details(truncate(ex.getMessage()))
                        .build());
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ErrorResponse> handleServerError(Exception ex) {
        log.error("Unhandled error", ex);
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                .body(ErrorResponse.builder()
                        .error("ServerError")
                        .code("SERVER_ERROR")       // optional
                        .message("Unexpected error")
                        .build());
    }

    private String truncate(String s) {
        if (s == null) return null;
        return s.length() > 200 ? s.substring(0, 200) + "…" : s;
    }
}
