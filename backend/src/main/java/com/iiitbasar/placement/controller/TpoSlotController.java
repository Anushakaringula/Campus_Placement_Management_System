package com.iiitbasar.placement.controller;

import com.iiitbasar.placement.dto.BlockSlotRequest;
import com.iiitbasar.placement.dto.SlotRequest;
import com.iiitbasar.placement.dto.SlotResponse;
import com.iiitbasar.placement.service.SlotService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/** The drive schedule. SecurityConfig allows only the TPO. */
@RestController
@RequestMapping("/api/tpo/slots")
public class TpoSlotController {

    private final SlotService slotService;

    public TpoSlotController(SlotService slotService) {
        this.slotService = slotService;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public SlotResponse createSlot(
            @AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody SlotRequest request) {

        return slotService.createSlot(Long.valueOf(jwt.getSubject()), request);
    }

    @GetMapping
    public List<SlotResponse> getSlots() {
        return slotService.getAllSlots();
    }

    @GetMapping("/{id}")
    public SlotResponse getSlot(@PathVariable Long id) {
        return slotService.getSlot(id);
    }

    @PutMapping("/{id}")
    public SlotResponse updateSlot(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable Long id,
            @Valid @RequestBody SlotRequest request) {

        return slotService.updateSlot(Long.valueOf(jwt.getSubject()), id, request);
    }

    @PatchMapping("/{id}/block")
    public SlotResponse blockSlot(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable Long id,
            @Valid @RequestBody BlockSlotRequest request) {

        return slotService.blockSlot(Long.valueOf(jwt.getSubject()), id, request.reason());
    }

    @PatchMapping("/{id}/unblock")
    public SlotResponse unblockSlot(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id) {
        return slotService.unblockSlot(Long.valueOf(jwt.getSubject()), id);
    }
}
