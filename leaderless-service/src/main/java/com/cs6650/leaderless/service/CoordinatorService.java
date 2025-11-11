package com.cs6650.leaderless.service;
import com.cs6650.leaderless.utils.LlProps;

import com.cs6650.kvcommon.dto.SetRequest;
import com.cs6650.kvcommon.dto.GetResponse;
import com.cs6650.kvcommon.dto.SetResponse;
import com.cs6650.kvcommon.dto.ReplicateRequest;
import com.cs6650.kvcommon.exception.KeyNotFoundException;
import com.cs6650.kvcommon.service.KVService;

import org.springframework.aot.generate.InMemoryGeneratedFiles;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import static java.util.concurrent.CompletableFuture.supplyAsync;

@Service
public class CoordinatorService {
  private final KVService kv;
  private final List<PeerClient> peers;
  private final ExecutorService pool = Executors.newFixedThreadPool(16);

  public CoordinatorService(KVService kv, LlProps props) {
    this.kv = kv;
    this.peers = props.getPeers().stream().map(PeerClient::new).toList();
  }

  public Optional<GetResponse> get(String key) {
    try {
      return Optional.ofNullable(kv.get(key));
    } catch (KeyNotFoundException e) {
      return Optional.empty();
    }
  }

  /** R=1: local debug read */
  public Optional<GetResponse> localRead(String key) {
    try {
      return Optional.ofNullable(kv.localRead(key));
    } catch (KeyNotFoundException e) {
      return Optional.empty();
    }
  }

  /** W=N: local write + replicate to ALL peers; succeed only if all peers ack 200 */
  public SetResponse set(String key, SetRequest body) {
    SetResponse ack = kv.set(key, body);

    ReplicateRequest payload = new ReplicateRequest();
    payload.setKey(key);
    payload.setValue(body.getValue());
    payload.setVersion(ack.getVersion());
    payload.setOriginId(ack.getNode());

    long ok = peers.stream()
        .map(pc -> supplyAsync(() -> pc.replicate(payload), pool))
        .map(CompletableFuture::join)
        .filter(Boolean::booleanValue)
        .count();

    if (ok != peers.size()) {
      throw new RuntimeException("WRITE_QUORUM_NOT_MET ok=" + ok + "/" + peers.size());
    }
    return ack;
  }
}

