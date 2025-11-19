package com.cs6650.leaderless.controller;

import com.cs6650.leaderless.service.CoordinatorService;

import com.cs6650.kvcommon.dto.SetRequest;
import com.cs6650.kvcommon.dto.SetResponse;

import jakarta.validation.Valid;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
public class LlController {
  private static final Logger log = LoggerFactory.getLogger(LlController.class);
  private final CoordinatorService svc;
  public LlController(CoordinatorService svc) { this.svc = svc; }

  @PutMapping("/kv/{key}")
  public ResponseEntity<?> set(@PathVariable String key, @Valid @RequestBody SetRequest body) {
    log.info("REQ PUT /v1/kv/{} body={}", key, body);
    try {
      SetResponse ack = svc.set(key, body);
      return ResponseEntity.status(HttpStatus.CREATED).body(ack);
    } catch (RuntimeException e) {
      long cost = System.currentTimeMillis();
      log.error("ERR PUT /v1/kv/{} costMs={} msg={}", key, cost, e.toString(), e);

      return ResponseEntity.status(503).body(e.getMessage());
    }
  }

  @GetMapping("/kv/{key}")
  public ResponseEntity<?> get(@PathVariable String key) {
    try {
      Thread.sleep(50);
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
    }

    return svc.get(key).<ResponseEntity<?>>map(ResponseEntity::ok)
        .orElseGet(() -> ResponseEntity.status(404).build());
  }

  @GetMapping("/debug/local_read/{key}")
  public ResponseEntity<?> localRead(@PathVariable String key) {
    return svc.localRead(key).<ResponseEntity<?>>map(ResponseEntity::ok)
        .orElseGet(() -> ResponseEntity.status(404).build());
  }

  @GetMapping("/health")
  public Map<String, Object> health() {
    return Map.of(
        "status", "UP",
        "timestamp", System.currentTimeMillis(),
        "uptimeMs", System.currentTimeMillis() - System.currentTimeMillis()
    );
  }
}
