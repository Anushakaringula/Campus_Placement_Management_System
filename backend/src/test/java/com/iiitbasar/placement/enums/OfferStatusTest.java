package com.iiitbasar.placement.enums;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class OfferStatusTest {

    @Test
    void onlyAReleasedOfferMovesAndNeverBack() {
        for (OfferStatus from : OfferStatus.values()) {
            for (OfferStatus to : OfferStatus.values()) {
                assertThat(from.canMoveTo(to)).as(from + " to " + to)
                    .isEqualTo(from == OfferStatus.RELEASED && to != OfferStatus.RELEASED);
            }
        }
    }
}
