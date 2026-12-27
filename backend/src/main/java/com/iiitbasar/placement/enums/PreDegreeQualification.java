package com.iiitbasar.placement.enums;

/** What a student completed between 10th class and the degree. Each student has one of them. */
public enum PreDegreeQualification {
    TWELFTH("12th / Intermediate"),
    PUC("PUC"),
    DIPLOMA("Diploma");

    private final String label;

    PreDegreeQualification(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }
}
