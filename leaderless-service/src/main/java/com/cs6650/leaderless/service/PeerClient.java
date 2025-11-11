package com.cs6650.leaderless.service;

import com.cs6650.kvcommon.dto.ReplicateRequest;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;

/** Minimal HTTP client that calls peer /v1/internal/replicate */
public class PeerClient {
  private final HttpClient http = HttpClient.newBuilder()
      .connectTimeout(Duration.ofSeconds(2)).build();
  private final String baseUrl;

  public PeerClient(String baseUrl) {
    this.baseUrl = baseUrl.endsWith("/") ? baseUrl : baseUrl + "/";
  }

  public boolean replicate(ReplicateRequest req) {
    String json = "{"
        + "\"key\":\"" + esc(req.getKey()) + "\","
        + "\"value\":\"" + esc(req.getValue()) + "\","
        + "\"version\":" + req.getVersion()
        + (req.getOriginId() != null ? ",\"originId\":\"" + esc(req.getOriginId()) + "\"" : "")
        + "}";

    HttpRequest r = HttpRequest.newBuilder(URI.create(baseUrl + "v1/internal/replicate"))
        .timeout(Duration.ofSeconds(1))
        .header("Content-Type", "application/json")
        .POST(HttpRequest.BodyPublishers.ofString(json))
        .build();
    try {
      HttpResponse<String> resp = http.send(r, HttpResponse.BodyHandlers.ofString());
      return resp.statusCode() == 200;
    } catch (Exception e) {
      return false;
    }
  }

  private static String esc(String s) { return s.replace("\\", "\\\\").replace("\"", "\\\""); }
}
