package com.iiitbasar.placement.controller;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * Tells the hosting platform that the application answers. It does not ask the database: a short database
 * outage must not make the platform restart a healthy application, and the check must not keep a
 * sleeping database awake.
 */
@RestController
public class HealthController {

    @GetMapping("/api/health")
    public Map<String, String> health() {
        return Map.of("status", "UP");
    }
}
