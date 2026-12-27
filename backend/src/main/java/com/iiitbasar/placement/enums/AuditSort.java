package com.iiitbasar.placement.enums;

import org.springframework.data.domain.Sort;

/** The only orders a client can ask for. The id makes each order complete, so no row moves between pages. */
public enum AuditSort {
    NEWEST(Sort.by("occurredAt", "id").descending()),
    OLDEST(Sort.by("occurredAt", "id")),
    ACTOR(Sort.by("actorName").and(Sort.by("id").descending())),
    ACTION(Sort.by("action").and(Sort.by("occurredAt", "id").descending()));

    private final Sort order;

    AuditSort(Sort order) {
        this.order = order;
    }

    public Sort order() {
        return order;
    }
}
