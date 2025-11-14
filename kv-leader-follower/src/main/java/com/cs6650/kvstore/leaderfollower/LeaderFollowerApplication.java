package com.cs6650.kvstore.leaderfollower;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.web.client.RestTemplate;

/**
 * Spring Boot application for Leader-Follower KV service
 */
@SpringBootApplication
public class LeaderFollowerApplication {

    public static void main(String[] args) {
        SpringApplication.run(LeaderFollowerApplication.class, args);
    }

    /**
     * RestTemplate for inter-node HTTP communication
     */
    @Bean
    public RestTemplate restTemplate() {
        return new RestTemplate();
    }
}