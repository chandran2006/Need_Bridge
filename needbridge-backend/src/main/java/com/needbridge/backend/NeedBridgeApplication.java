package com.needbridge.backend;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
public class NeedBridgeApplication {
    public static void main(String[] args) {
        SpringApplication.run(NeedBridgeApplication.class, args);
    }
}
