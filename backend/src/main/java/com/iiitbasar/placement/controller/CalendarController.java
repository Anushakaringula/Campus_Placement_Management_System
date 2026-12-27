package com.iiitbasar.placement.controller;

import com.iiitbasar.placement.dto.CalendarEvent;
import com.iiitbasar.placement.service.CalendarService;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;

/** Read only. `from` and `to` are days such as 2027-01-31, and both are included. */
@RestController
@RequestMapping("/api")
public class CalendarController {

    private final CalendarService calendarService;

    public CalendarController(CalendarService calendarService) {
        this.calendarService = calendarService;
    }

    @GetMapping("/students/me/calendar")
    public List<CalendarEvent> forStudent(
            @AuthenticationPrincipal Jwt jwt, @RequestParam LocalDate from, @RequestParam LocalDate to) {
        return calendarService.forStudent(Long.valueOf(jwt.getSubject()), from, to);
    }

    @GetMapping("/company/calendar")
    public List<CalendarEvent> forCompany(
            @AuthenticationPrincipal Jwt jwt, @RequestParam LocalDate from, @RequestParam LocalDate to) {
        return calendarService.forCompany(Long.valueOf(jwt.getSubject()), from, to);
    }

    @GetMapping("/tpo/calendar")
    public List<CalendarEvent> forTpo(
            @RequestParam LocalDate from, @RequestParam LocalDate to, @RequestParam(required = false) Long companyId) {
        return calendarService.forTpo(companyId, from, to);
    }
}
