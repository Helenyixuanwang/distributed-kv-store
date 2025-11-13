package com.cs6650.leaderless.utils;

import com.cs6650.kvcommon.service.KVService;
import com.cs6650.leaderless.service.HttpKVClient;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.client.RestTemplate;

@Configuration
public class KvClientConfig {

  @Bean
  public RestTemplate restTemplate() {
    return new RestTemplate();
  }

  @Bean
  public KVService kvService(RestTemplate rt,
      @Value("${LOCAL_KV_BASEURL:http://localhost:8081}") String baseUrl) {
    return new HttpKVClient(baseUrl, rt);
  }
}
