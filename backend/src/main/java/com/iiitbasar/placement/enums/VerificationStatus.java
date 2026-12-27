package com.iiitbasar.placement.enums;

/**
 * PENDING -> VERIFIED or REJECTED (by the TPO).
 * VERIFIED -> REJECTED when the TPO returns a profile for correction.
 * REJECTED -> PENDING when the student saves a corrected profile.
 * VERIFIED -> PENDING when the student adds a detail that was missing.
 */
public enum VerificationStatus {
    PENDING,
    VERIFIED,
    REJECTED
}
