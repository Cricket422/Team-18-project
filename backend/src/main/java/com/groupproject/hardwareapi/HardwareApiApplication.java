package com.groupproject.hardwareapi;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * Entry point. {@code @SpringBootApplication} turns on component scanning, so Spring finds every
 * {@code @RestController}, {@code @Service} and {@code @Repository} in this package and below.
 */
@SpringBootApplication
public class HardwareApiApplication {

    public static void main(String[] args) {
        SpringApplication.run(HardwareApiApplication.class, args);
    }
}
