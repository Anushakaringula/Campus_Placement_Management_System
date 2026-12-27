package com.iiitbasar.placement.service;

import com.iiitbasar.placement.enums.InterviewMode;

import java.util.Map;

/** What each mode needs. The same for an interview and for a whole round. */
final class PlaceRules {

    private PlaceRules() {
    }

    /** `event` completes the message, such as "interview". */
    static void check(
            Map<String, String> errors, String event, InterviewMode mode, String venue, String meetingLink) {

        if (mode == InterviewMode.ONLINE) {
            if (meetingLink == null) {
                errors.put("meetingLink", "Add a meeting link for an online " + event);
            }
            if (venue != null) {
                errors.put("venue", "An online " + event + " does not have a venue");
            }
        } else {
            if (venue == null) {
                errors.put("venue", "Add a venue for an offline " + event);
            }
            if (meetingLink != null) {
                errors.put("meetingLink", "An offline " + event + " does not have a meeting link");
            }
        }
    }
}
