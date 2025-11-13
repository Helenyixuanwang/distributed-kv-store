package com.cs6650.leaderless.controller;

import com.cs6650.kvcommon.dto.ReplicateRequest;

import com.cs6650.kvcommon.service.KVService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/v1/internal")
public class ReplicationController {
  private final KVService kv;
  public ReplicationController(KVService kv) { this.kv = kv; }

  @PostMapping("/replicate")
  public ResponseEntity<?> replicate(@RequestBody ReplicateRequest req) {
    kv.applyReplica(req);
    return ResponseEntity.ok().build();
  }
}