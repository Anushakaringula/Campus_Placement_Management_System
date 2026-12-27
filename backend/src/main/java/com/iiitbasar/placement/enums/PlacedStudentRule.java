package com.iiitbasar.placement.enums;

/** What a placed student can still apply for. One value, so the choices cannot contradict each other. */
public enum PlacedStudentRule {
    NO_JOBS,
    /** Only jobs that pay enough. The policy says how much that is. */
    DREAM_JOBS,
    ANY_JOB
}
