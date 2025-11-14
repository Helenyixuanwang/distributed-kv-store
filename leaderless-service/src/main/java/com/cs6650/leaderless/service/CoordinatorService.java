package com.cs6650.leaderless.service;

import com.cs6650.kvcommon.exception.KeyNotFoundException;
import com.cs6650.kvcommon.service.KVService;
import com.cs6650.leaderless.utils.LlProps;

import com.cs6650.kvcommon.dto.SetRequest;
import com.cs6650.kvcommon.dto.GetResponse;
import com.cs6650.kvcommon.dto.SetResponse;
import com.cs6650.kvcommon.dto.ReplicateRequest;

import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import static java.util.concurrent.CompletableFuture.supplyAsync;

@Service
public class CoordinatorService {

  private static final org.slf4j.Logger log =
      org.slf4j.LoggerFactory.getLogger(CoordinatorService.class);

  private final KVService kv;
  private final List<PeerClient> peers;
  private final ExecutorService pool = Executors.newFixedThreadPool(16);
  private static final long PEER_TIMEOUT_MS = 800; // 复制超时

  public CoordinatorService(KVService kv, LlProps props) {
    this.kv = kv;
    this.peers = props.getPeers().stream().map(PeerClient::new).toList();
  }

  /** R = 1: local get only */
  public Optional<GetResponse> get(String key) {
    try {
      return Optional.ofNullable(kv.get(key));
    } catch (KeyNotFoundException e) {
      return Optional.empty();
    }
  }

  /** R = 1: local debug read */
  public Optional<GetResponse> localRead(String key) {
    try {
      return Optional.ofNullable(kv.localRead(key));
    } catch (KeyNotFoundException e) {
      return Optional.empty();
    }
  }

  /**
   * W = N leaderless write：
   */
  public SetResponse set(String key, SetRequest body) {
    SetResponse ack = kv.set(key, body);

    int peersCount = peers.size();
    int N = 1 + peersCount;
    int W = N;

    log.info("Leaderless SET start key={} N={} (1 local + {} peers) W={}",
        key, N, peersCount, W);

    if (peersCount == 0) {
      log.info("Leaderless SET key={} no peers configured, treat as single-node N=1,W=1", key);
      return ack;
    }

    ReplicateRequest payload = new ReplicateRequest();
    payload.setKey(key);
    payload.setValue(body.getValue());
    payload.setVersion(ack.getVersion());
    payload.setOriginId(ack.getNode());

    List<CompletableFuture<Boolean>> futures = peers.stream()
        .map(pc -> supplyAsync(() -> pc.replicate(payload), pool)
            .orTimeout(PEER_TIMEOUT_MS, java.util.concurrent.TimeUnit.MILLISECONDS)
            .exceptionally(ex -> {
              log.warn("Leaderless SET peer replicate failed key={} reason={}",
                  key, ex.toString());
              return false;
            })
        )
        .toList();

    long peerOk = futures.stream()
        .map(CompletableFuture::join)
        .filter(Boolean::booleanValue)
        .count();

    long acks = 1 + peerOk;

    if (acks < W) {
      log.warn("Leaderless SET FAILED key={} acks={}/{} (need W={}) peerSuccess={}/{}",
          key, acks, N, W, peerOk, peersCount);
      throw new RuntimeException(
          "WRITE_QUORUM_NOT_MET: acks=" + acks + " < W=" + W + " (N=" + N + ")");
    }

    log.info("Leaderless SET OK key={} acks={}/{} (need W={}) peerSuccess={}/{}",
        key, acks, N, W, peerOk, peersCount);
    return ack;
  }
}
