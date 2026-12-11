package com.safesense;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * SAFE SENSE - "Predict. Prevent. Protect. Improve."
 * People report. AI understands. Government acts. SAFE SENSE improves.
 */
@SpringBootApplication
@EnableScheduling
@ConfigurationPropertiesScan
public class SafeSenseApplication {

    public static void main(String[] args) {
        SpringApplication.run(SafeSenseApplication.class, args);
    }
}
