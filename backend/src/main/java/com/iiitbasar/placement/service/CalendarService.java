package com.iiitbasar.placement.service;

import com.iiitbasar.placement.dto.CalendarEvent;
import com.iiitbasar.placement.enums.CalendarEventType;
import com.iiitbasar.placement.exception.InvalidFieldsException;
import com.iiitbasar.placement.repository.CalendarRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import static com.iiitbasar.placement.service.DisplayTime.TIME;

/** A read-only view of the other modules' records. A record is changed on its own page. */
@Service
@Transactional(readOnly = true)
public class CalendarService {

    /** Enough for a month with the days around it. A longer range could return the whole database. */
    static final int MAXIMUM_DAYS = 62;

    /** Rounds have no end in the database. This is only used to warn, never to refuse. */
    static final Duration ASSUMED_LENGTH = Duration.ofHours(1);

    private static final Set<String> STILL_PLANNED = Set.of("SCHEDULED", "ONGOING", "OPEN");

    private final CalendarRepository repository;
    private final Clock clock;

    public CalendarService(CalendarRepository repository, Clock clock) {
        this.repository = repository;
        this.clock = clock;
    }

    // userId always comes from the JWT. Both days are included.

    public List<CalendarEvent> forStudent(Long userId, LocalDate from, LocalDate to) {
        checkRange(from, to);
        return withConflicts(
            repository.forStudent(userId, from.atStartOfDay(), to.plusDays(1).atStartOfDay(), now()), now());
    }

    public List<CalendarEvent> forCompany(Long userId, LocalDate from, LocalDate to) {
        checkRange(from, to);
        return withConflicts(
            repository.forCompany(userId, from.atStartOfDay(), to.plusDays(1).atStartOfDay(), now()), now());
    }

    public List<CalendarEvent> forTpo(Long companyId, LocalDate from, LocalDate to) {
        checkRange(from, to);
        return withConflicts(
            repository.forTpo(companyId, from.atStartOfDay(), to.plusDays(1).atStartOfDay(), now()), now());
    }

    private static void checkRange(LocalDate from, LocalDate to) {
        if (to.isBefore(from)) {
            throw new InvalidFieldsException("Validation failed", Map.of("to", "The last day is before the first day"));
        }
        if (ChronoUnit.DAYS.between(from, to) >= MAXIMUM_DAYS) {
            throw new InvalidFieldsException("Validation failed",
                Map.of("to", "Choose at most " + MAXIMUM_DAYS + " days"));
        }
    }

    private LocalDateTime now() {
        return LocalDateTime.now(clock);
    }

    // Conflicts. Slots, drives and the interviews of one student cannot overlap each other: the database refuses it.

    /**
     * Warns about two kinds of conflict among the entries that the viewer sees:
     * one student has to be at two places, and two interviews start in the same place at the same time.
     */
    static List<CalendarEvent> withConflicts(List<CalendarEvent> events, LocalDateTime now) {

        Map<CalendarEvent, List<String>> found = new HashMap<>();

        List<CalendarEvent> open = events.stream()
                .filter(event -> !event.allDay() && STILL_PLANNED.contains(event.status()) && end(event).isAfter(now))
                .toList();

        forEachPair(open, CalendarEvent::studentId, (first, second) -> {
            // The interviews of a company often take place during its own drive.
            boolean sameVisit = Objects.equals(first.companyName(), second.companyName())
                    && (first.type() == CalendarEventType.DRIVE || second.type() == CalendarEventType.DRIVE);
            if (!sameVisit) {
                add(found, first, "Overlaps with " + name(second));
                add(found, second, "Overlaps with " + name(first));
            }
        });

        forEachPair(open, CalendarEvent::placeKey, (first, second) -> {
            // One student twice was already found above.
            if (first.startAt().equals(second.startAt()) && !Objects.equals(first.studentId(), second.studentId())) {
                add(found, first, "Same time and place as " + name(second));
                add(found, second, "Same time and place as " + name(first));
            }
        });

        return events.stream()
                .map(event -> found.containsKey(event) ? event.withConflicts(found.get(event)) : event)
                .toList();
    }

    private interface Pair {
        void accept(CalendarEvent first, CalendarEvent second);
    }

    /** Every two entries with the same key whose times overlap. The entries are sorted by their start. */
    private static void forEachPair(List<CalendarEvent> events, Function<CalendarEvent, Object> key, Pair action) {

        events.stream()
                .filter(event -> key.apply(event) != null)
                .collect(Collectors.groupingBy(key))
                .values()
                .forEach(group -> {
                    for (int i = 0; i < group.size(); i++) {
                        for (int k = i + 1; k < group.size(); k++) {
                            // Half open, as for slots: one that starts when the other ends does not overlap.
                            if (!group.get(k).startAt().isBefore(end(group.get(i)))) {
                                break;
                            }
                            action.accept(group.get(i), group.get(k));
                        }
                    }
                });
    }

    private static void add(Map<CalendarEvent, List<String>> found, CalendarEvent event, String text) {
        found.computeIfAbsent(event, ignored -> new ArrayList<>()).add(text);
    }

    private static LocalDateTime end(CalendarEvent event) {
        return event.endAt() == null ? event.startAt().plus(ASSUMED_LENGTH) : event.endAt();
    }

    /** "HR interview at Company A (Ravi Rao), 10:30 AM" */
    private static String name(CalendarEvent event) {
        return event.title() + " at " + event.companyName()
            + (event.studentName() == null ? "" : " (" + event.studentName() + ")")
            + ", " + TIME.format(event.startAt());
    }
}
