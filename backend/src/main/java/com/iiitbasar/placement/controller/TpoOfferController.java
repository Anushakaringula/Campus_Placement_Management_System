package com.iiitbasar.placement.controller;

import com.iiitbasar.placement.dto.OfferQuery;
import com.iiitbasar.placement.dto.OfferResponse;
import com.iiitbasar.placement.dto.OfferSummary;
import com.iiitbasar.placement.dto.PageResponse;
import com.iiitbasar.placement.service.OfferService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;

/** Read only: an offer is between the company and the student. */
@RestController
@RequestMapping("/api/tpo/offers")
public class TpoOfferController {

    private final OfferService offerService;

    public TpoOfferController(OfferService offerService) {
        this.offerService = offerService;
    }

    /** The parameters are read from the query string, such as ?status=ACCEPTED&branch=CSE. */
    @GetMapping
    public PageResponse<OfferResponse> search(@Valid OfferQuery query) {
        return offerService.search(query);
    }

    @GetMapping("/summary")
    public OfferSummary getSummary() {
        return offerService.getSummary();
    }

    @GetMapping("/{id}")
    public OfferResponse getOffer(@PathVariable Long id) {
        return offerService.getOffer(id);
    }
}
