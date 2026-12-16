package com.flowops360;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * FlowOps 360 — Enterprise Order-to-Cash, Inventory & Fulfillment SaaS Platform.
 */
@SpringBootApplication
@EnableScheduling
public class FlowOpsApplication {

    public static void main(String[] args) {
        SpringApplication.run(FlowOpsApplication.class, args);
    }
}
