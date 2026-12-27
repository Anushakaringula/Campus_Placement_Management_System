package com.iiitbasar.placement.controller;

import com.iiitbasar.placement.dto.OfferRequest;
import com.iiitbasar.placement.dto.OfferResponse;
import com.iiitbasar.placement.dto.RevokeOfferRequest;
import com.iiitbasar.placement.service.OfferService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/company")
public class CompanyOfferController {

    private final OfferService offerService;

    public CompanyOfferController(OfferService offerService) {
        this.offerService = offerService;
    }

    @GetMapping("/offers")
    public List<OfferResponse> getOffers(@AuthenticationPrincipal Jwt jwt) {
        return offerService.getCompanyOffers(userId(jwt));
    }

    @GetMapping("/offers/{id}")
    public OfferResponse getOffer(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id) {
        return offerService.getCompanyOffer(userId(jwt), id);
    }

    @PatchMapping("/offers/{id}/revoke")
    public OfferResponse revoke(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable Long id,
            @Valid @RequestBody RevokeOfferRequest request) {

        return offerService.revoke(userId(jwt), id, request.reason());
    }

    @GetMapping("/applications/{applicationId}/offers")
    public List<OfferResponse> getApplicationOffers(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable Long applicationId) {

        return offerService.getApplicationOffers(userId(jwt), applicationId);
    }

    @PostMapping("/applications/{applicationId}/offers")
    @ResponseStatus(HttpStatus.CREATED)
    public OfferResponse release(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable Long applicationId,
            @Valid @RequestBody OfferRequest request) {

        return offerService.release(userId(jwt), applicationId, request);
    }

    private Long userId(Jwt jwt) {
        return Long.valueOf(jwt.getSubject());
    }
}
