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
  private static final org.slf4j.Logger log = org.slf4j.LoggerFactory.getLogger(CoordinatorService.class);

  private final KVService kv;
  private final List<PeerClient> peers;
  private final ExecutorService pool = Executors.newFixedThreadPool(16);
  private static final long PEER_TIMEOUT_MS = 800;

  public CoordinatorService(KVService kv, LlProps props) {
    this.kv = kv;
    this.peers = props.getPeers().stream().map(PeerClient::new).toList();
  }

  /** R=1: local get only */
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

  /** W=N: local write + replicate to ALL peers */
  public SetResponse set(String key, SetRequest body) {
    SetResponse ack = kv.set(key, body);
    int peersCount = peers.size();
    int N = 1 + peersCount;
    Integer reqW = null;
    try {
      reqW = (Integer) SetRequest.class.getMethod("getW").invoke(body);
    } catch (Throwable ignore) {}
    int defaultW = (N == 1) ? 1 : (N / 2 + 1);
    int W = (reqW != null && reqW > 0) ? reqW : defaultW;

    log.info("SET key={} N={} W={} peers={}", key, N, W, peersCount);

    long acks = 1;

    if (W <= 1 || peersCount == 0) {
      log.info("ACKS {}/{} (need W={}) -> success (short-circuit)", acks, N, W);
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
              log.warn("PEER TIMEOUT/ERR key={} ex={}", key, ex.toString());
              return false;
            }))
        .toList();

    long ok = futures.stream().map(CompletableFuture::join).filter(Boolean::booleanValue).count();
    acks += ok;

    log.info("ACKS {}/{} (need W={}) (peerOK={})", acks, N, W, ok);
    if (acks < W) {
      throw new RuntimeException("W quorum not met: acks=" + acks + " < W=" + W);
    }
    return ack;
  }
}