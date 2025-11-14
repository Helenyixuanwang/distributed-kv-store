package com.cs6650.leaderless.service;

import com.cs6650.kvcommon.dto.*;
import com.cs6650.kvcommon.exception.KeyNotFoundException;
import com.cs6650.kvcommon.service.KVService;
import org.springframework.http.*;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestTemplate;

public class HttpKVClient implements KVService {

  private final String base; // e.g. http://kv1:8081
  private final RestTemplate rt;

  public HttpKVClient(String baseUrl, RestTemplate rt) {
    if (baseUrl.endsWith("/")) baseUrl = baseUrl.substring(0, baseUrl.length() - 1);
    this.base = baseUrl;
    this.rt = rt;
  }

  @Override
  public SetResponse set(String key, SetRequest request) {
    String url = base + "/v1/kv/" + key;
    HttpHeaders h = new HttpHeaders();
    h.setContentType(MediaType.APPLICATION_JSON);
    ResponseEntity<SetResponse> resp =
        rt.exchange(url, HttpMethod.PUT, new HttpEntity<>(request, h), SetResponse.class);
    return resp.getBody();
  }

  @Override
  public GetResponse get(String key) {
    String url = base + "/v1/kv/" + key;
    try {
      return rt.getForObject(url, GetResponse.class);
    } catch (HttpClientErrorException.NotFound e) {
      throw new KeyNotFoundException(key);
    }
  }

  @Override
  public GetResponse localRead(String key) {
    String url = base + "/v1/debug/local_read/" + key;
    try {
      return rt.getForObject(url, GetResponse.class);
    } catch (HttpClientErrorException.NotFound e) {
      throw new KeyNotFoundException(key);
    }
  }

  @Override
  public boolean applyReplica(ReplicateRequest req) {
    String url = base + "/v1/internal/replicate";
    HttpHeaders h = new HttpHeaders();
    h.setContentType(MediaType.APPLICATION_JSON);
    ResponseEntity<Void> resp =
        rt.exchange(url, HttpMethod.POST, new HttpEntity<>(req, h), Void.class);
    return resp.getStatusCode().is2xxSuccessful();
  }
}
