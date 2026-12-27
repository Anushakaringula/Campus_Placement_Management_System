package com.iiitbasar.placement.dto;

import com.iiitbasar.placement.entity.Resume;

/** The version that a student submitted with an application, as seen by that student. */
public record SubmittedResume(
    Long id,
    Integer version,
    String fileName
) {

    /** Null for an application with a link or without a resume. */
    public static SubmittedResume of(Resume resume) {
        return resume == null
                ? null
                : new SubmittedResume(resume.getId(), resume.getVersion(), resume.getFileName());
    }
}
