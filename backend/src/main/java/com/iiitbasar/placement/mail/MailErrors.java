package com.iiitbasar.placement.mail;

import org.springframework.core.NestedExceptionUtils;
import org.springframework.mail.MailAuthenticationException;

/** Describes a failure for the log. Only the kind, because mail errors can contain addresses and contents. */
public final class MailErrors {

    private MailErrors() {
    }

    public static String describe(RuntimeException error) {

        if (error instanceof MailAuthenticationException) {
            return "the mail service refused the login. Check MAIL_USERNAME and MAIL_PASSWORD, or for Brevo "
                + "BREVO_API_KEY and its list of authorised IP addresses";
        }

        return error.getClass().getSimpleName() + " caused by "
            + NestedExceptionUtils.getMostSpecificCause(error).getClass().getSimpleName()
            + ". Check the MAIL_ settings";
    }
}
