package com.iiitbasar.placement.controller;

import com.iiitbasar.placement.service.DatabaseCheck;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
public class HealthController {

    private final DatabaseCheck databaseCheck;

    public HealthController(DatabaseCheck databaseCheck) {
        this.databaseCheck = databaseCheck;
    }

    /**
     * Tells the hosting platform that the application answers. It does not ask the database: a short database
     * outage must not make the platform restart a healthy application, and the check must not keep a
     * sleeping database awake.
     */
    @GetMapping("/api/health")
    public Map<String, String> health() {
        return Map.of("status", "UP");
    }

    /** For people: whether the application can work, which needs the database. 503 if it cannot. */
    @GetMapping("/api/health/ready")
    public ResponseEntity<Map<String, String>> ready() {
        return databaseCheck.isUp()
                ? ResponseEntity.ok(Map.of("status", "UP"))
                : ResponseEntity.status(503).body(Map.of("status", "DOWN"));
    }
}
