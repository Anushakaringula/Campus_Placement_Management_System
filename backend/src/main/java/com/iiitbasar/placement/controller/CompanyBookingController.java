package com.iiitbasar.placement.controller;

import com.iiitbasar.placement.dto.AvailableSlotResponse;
import com.iiitbasar.placement.dto.BookingRequest;
import com.iiitbasar.placement.dto.BookingResponse;
import com.iiitbasar.placement.service.BookingService;
import com.iiitbasar.placement.service.SlotService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/** Available slots and the logged-in company's own requests. The owner always comes from the token. */
@RestController
@RequestMapping("/api/company")
public class CompanyBookingController {

    private final SlotService slotService;
    private final BookingService bookingService;

    public CompanyBookingController(SlotService slotService, BookingService bookingService) {
        this.slotService = slotService;
        this.bookingService = bookingService;
    }

    @GetMapping("/slots/available")
    public List<AvailableSlotResponse> getAvailableSlots() {
        return slotService.getBookableSlots();
    }

    @PostMapping("/booking-requests")
    @ResponseStatus(HttpStatus.CREATED)
    public BookingResponse requestSlot(
            @AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody BookingRequest request) {

        return bookingService.requestSlot(Long.valueOf(jwt.getSubject()), request);
    }

    @GetMapping("/booking-requests")
    public List<BookingResponse> getRequests(@AuthenticationPrincipal Jwt jwt) {
        return bookingService.getCompanyRequests(Long.valueOf(jwt.getSubject()));
    }

    @GetMapping("/booking-requests/{id}")
    public BookingResponse getRequest(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id) {
        return bookingService.getCompanyRequest(Long.valueOf(jwt.getSubject()), id);
    }

    @PatchMapping("/booking-requests/{id}/cancel")
    public BookingResponse cancelRequest(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id) {
        return bookingService.cancelRequest(Long.valueOf(jwt.getSubject()), id);
    }
}
