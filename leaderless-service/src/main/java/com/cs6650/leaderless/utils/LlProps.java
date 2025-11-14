package com.cs6650.leaderless.utils;

import com.cs6650.leaderless.controller.LlController;
import java.util.Collections;
import lombok.Getter;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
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
import org.springframework.stereotype.Component;

@Component
public class LlProps {

  private static final Logger log = LoggerFactory.getLogger(LlProps.class);
  private final String peersRaw;
  @Getter
  private List<String> peers = Collections.emptyList();

  public LlProps(@Value("${LL_PEERS:}") String peersRaw) {
    this.peersRaw = peersRaw;
  }

  @PostConstruct
  public void init() {
    if (peersRaw == null || peersRaw.isBlank()) {
      peers = Collections.emptyList();
    } else {
      peers = Arrays.stream(peersRaw.split(","))
          .map(String::trim)
          .filter(s -> !s.isEmpty())
          .toList();
    }
    log.info("LL peers from LL_PEERS env = {}", peers);
  }

}