package com.cs6650.leaderless.service;

import com.cs6650.kvcommon.dto.ReplicateRequest;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** 调用“对端 leaderless-service”的 /v1/internal/replicate */
public class PeerClient {
  private static final Logger log = LoggerFactory.getLogger(PeerClient.class);

  private final HttpClient http = HttpClient.newBuilder()
      .connectTimeout(Duration.ofMillis(500))
      .build();
  private final String baseUrl;  // e.g. http://l2:8080/

  public PeerClient(String baseUrl) {
    // 统一加上结尾 /
    if (!baseUrl.endsWith("/")) {
      baseUrl = baseUrl + "/";
    }
    this.baseUrl = baseUrl;
    log.info("[PeerClient] created for peer baseUrl={}", this.baseUrl);
  }

  public boolean replicate(ReplicateRequest req) {
    String url = baseUrl + "v1/internal/replicate";
    String json = "{"
        + "\"key\":\"" + esc(req.getKey()) + "\","
        + "\"value\":\"" + esc(req.getValue()) + "\","
        + "\"version\":" + req.getVersion()
        + (req.getOriginId() != null ? ",\"originId\":\"" + esc(req.getOriginId()) + "\"" : "")
        + "}";

    HttpRequest r = HttpRequest.newBuilder(URI.create(url))
        .timeout(Duration.ofMillis(800))
        .header("Content-Type", "application/json")
        .POST(HttpRequest.BodyPublishers.ofString(json))
        .build();

    try {
      log.info("[PeerClient] replicate to {} body={}", url, json);
      HttpResponse<String> resp = http.send(r, HttpResponse.BodyHandlers.ofString());
      log.info("[PeerClient] peer {} responded status={} body={}",
          url, resp.statusCode(), resp.body());
      return resp.statusCode() >= 200 && resp.statusCode() < 300;
    } catch (Exception e) {
      log.warn("[PeerClient] replicate to {} failed: {}", url, e.toString());
      return false;
    }
  }

  private static String esc(String s) {
    return s == null ? "" :
        s.replace("\\", "\\\\").replace("\"", "\\\"");
  }
}
