package com.cs6650.leaderless.utils;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

import java.util.ArrayList;
import java.util.List;

@Configuration
@ConfigurationProperties(prefix = "ll")
public class LlProps {
  private List<String> peers = new ArrayList<>();

  public List<String> getPeers() { return peers; }
  public void setPeers(List<String> peers) { this.peers = peers; }
}