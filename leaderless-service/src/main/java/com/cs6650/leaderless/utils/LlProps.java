package com.cs6650.leaderless.utils;

import com.cs6650.leaderless.controller.LlController;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

import java.util.ArrayList;
import java.util.List;

import jakarta.annotation.PostConstruct;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

@Configuration
@ConfigurationProperties(prefix = "ll")
public class LlProps {
  private static final Logger log = LoggerFactory.getLogger(LlController.class);
  private List<String> peers = new ArrayList<>();

  public List<String> getPeers() { return peers; }
  public void setPeers(List<String> peers) { this.peers = peers; }

  @PostConstruct
  public void loadFromEnvIfEmpty() {
    if (peers == null || peers.isEmpty()) {
      String env = System.getenv("LL_PEERS");
      if (env != null && !env.isBlank()) {
        peers = Arrays.stream(env.split(","))
            .map(String::trim)
            .filter(s -> !s.isEmpty())
            .toList();
      }
    }
    log.info("LL peers = {}", peers);
  }
}
