package com.cs6650.leaderless.controller;

import com.cs6650.kvcommon.dto.ReplicateRequest;
import com.cs6650.kvcommon.service.KVService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/internal")
public class ReplicationController {

  private static final Logger log = LoggerFactory.getLogger(ReplicationController.class);

  private final KVService kv;

  public ReplicationController(KVService kv) {
    this.kv = kv;
    log.info(">>> ReplicationController initialized");
  }

  @PostMapping("/replicate")
  public ResponseEntity<?> replicate(@RequestBody ReplicateRequest req) {
    log.info(">>> /v1/internal/replicate key={} ver={} origin={}",
        req.getKey(), req.getVersion(), req.getOriginId());
    try {
      Thread.sleep(100);
    } catch (InterruptedException e) {
      throw new RuntimeException(e);
    }
    kv.applyReplica(req);
    return ResponseEntity.ok().build();
  }
}
