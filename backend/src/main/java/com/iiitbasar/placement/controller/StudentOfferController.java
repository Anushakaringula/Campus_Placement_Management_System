package com.iiitbasar.placement.controller;

import com.iiitbasar.placement.dto.DeclineOfferRequest;
import com.iiitbasar.placement.dto.OfferResponse;
import com.iiitbasar.placement.service.OfferService;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/students/me/offers")
public class StudentOfferController {

    private final OfferService offerService;

    public StudentOfferController(OfferService offerService) {
        this.offerService = offerService;
    }

    @GetMapping
    public List<OfferResponse> getOffers(@AuthenticationPrincipal Jwt jwt) {
        return offerService.getStudentOffers(userId(jwt));
    }

    @GetMapping("/{id}")
    public OfferResponse getOffer(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id) {
        return offerService.getStudentOffer(userId(jwt), id);
    }

    @PatchMapping("/{id}/accept")
    public OfferResponse accept(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id) {
        return offerService.accept(userId(jwt), id);
    }

    @PatchMapping("/{id}/decline")
    public OfferResponse decline(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable Long id,
            @Valid @RequestBody DeclineOfferRequest request) {

        return offerService.decline(userId(jwt), id, request.reason());
    }

    private Long userId(Jwt jwt) {
        return Long.valueOf(jwt.getSubject());
    }
}
