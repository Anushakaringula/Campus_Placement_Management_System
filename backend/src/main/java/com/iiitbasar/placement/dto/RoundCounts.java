package com.iiitbasar.placement.dto;

import com.fasterxml.jackson.annotation.JsonIgnore;

/**
 * Candidates of one round. The first five after `candidates` add up to it.
 * `left` counts candidates without a decision whose application has ended, for example because the
 * student withdrew. They are part of pending or present too, and nobody waits for their result.
 */
public record RoundCounts(
    @JsonIgnore Long roundId,
    long candidates,
    long pending,
    long present,
    long passed,
    long failed,
    long absent,
    long left
) {

    public static RoundCounts none(Long roundId) {
        return new RoundCounts(roundId, 0, 0, 0, 0, 0, 0, 0);
    }
}
