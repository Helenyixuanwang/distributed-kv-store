package com.cs6650.leaderless;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication(scanBasePackages = "com.cs6650.leaderless")
public class LeaderlessApplication {
  public static void main(String[] args) {
    SpringApplication.run(LeaderlessApplication.class, args);
  }
}