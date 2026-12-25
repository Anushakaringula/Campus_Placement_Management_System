package com.iiitbasar.placement.dto;

import java.util.List;

/** A drive with its jobs: JobResponse for the TPO and company, StudentJobResponse for students. */
public record DriveDetailsResponse<T>(
    DriveResponse drive,
    List<T> jobs
) {
}
