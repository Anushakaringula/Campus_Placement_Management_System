package com.iiitbasar.placement.enums;

/** What happens in a round. Tests are held outside the portal, which only records the outcome. */
public enum RoundType {
    APTITUDE,
    TECHNICAL_MCQ,
    CODING,
    GROUP_DISCUSSION,
    TECHNICAL_INTERVIEW,
    HR_INTERVIEW,
    CUSTOM;

    /** Each candidate then gets an own time and place through the interview module. */
    public boolean usesInterviews() {
        return this == TECHNICAL_INTERVIEW || this == HR_INTERVIEW;
    }
}
