package com.iiitbasar.placement.enums;

/** One line of the eligibility breakdown, in the order in which students see them. */
public enum EligibilityRule {
    CAMPUS_SELECTION("Campus selection"),
    ACCEPTED_OFFERS("Accepted offers"),
    DREAM_SALARY("Dream job: salary"),
    DREAM_INCREASE("Dream job: increase"),
    PLACEMENT_BATCH("Batch in campus placement"),
    VERIFICATION("Profile verification"),
    CGPA("CGPA"),
    GRADUATION_YEAR("Graduation year"),
    BRANCH("Branch"),
    TENTH_PERCENTAGE("10th percentage"),
    PRE_DEGREE_PERCENTAGE("12th / PUC / Diploma percentage"),
    ACTIVE_BACKLOGS("Active backlogs"),
    TOTAL_BACKLOGS("Total backlogs (including cleared)"),
    SKILLS("Skills (self-declared)");

    private final String label;

    EligibilityRule(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }
}
