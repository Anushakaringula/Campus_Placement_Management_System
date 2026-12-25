package com.iiitbasar.placement.controller;

import com.iiitbasar.placement.dto.ApproveBookingRequest;
import com.iiitbasar.placement.dto.BookingResponse;
import com.iiitbasar.placement.dto.RejectBookingRequest;
import com.iiitbasar.placement.service.BookingService;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/** The TPO reviews booking requests. The reviewer always comes from the token. */
@RestController
@RequestMapping("/api/tpo/booking-requests")
public class TpoBookingController {

    private final BookingService bookingService;

    public TpoBookingController(BookingService bookingService) {
        this.bookingService = bookingService;
    }

    @GetMapping
    public List<BookingResponse> getRequests() {
        return bookingService.getAllRequests();
    }

    @GetMapping("/{id}")
    public BookingResponse getRequest(@PathVariable Long id) {
        return bookingService.getRequest(id);
    }

    @PatchMapping("/{id}/approve")
    public BookingResponse approve(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable Long id,
            @Valid @RequestBody ApproveBookingRequest request) {

        return bookingService.approve(Long.valueOf(jwt.getSubject()), id, request);
    }

    @PatchMapping("/{id}/reject")
    public BookingResponse reject(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable Long id,
            @Valid @RequestBody RejectBookingRequest request) {

        return bookingService.reject(Long.valueOf(jwt.getSubject()), id, request.reason());
    }
}
