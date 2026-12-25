package com.iiitbasar.placement;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * Entry point of the backend.
 *
 * Because this class sits in the root package (com.iiitbasar.placement), Spring scans
 * this package and every sub-package (controller, service, repository, ...) for components.
 */
@SpringBootApplication
public class PlacementApplication {

    public static void main(String[] args) {
        SpringApplication.run(PlacementApplication.class, args);
    }
}
