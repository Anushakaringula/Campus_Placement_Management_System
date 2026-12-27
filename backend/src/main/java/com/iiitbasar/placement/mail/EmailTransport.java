package com.iiitbasar.placement.mail;

/**
 * How an email leaves the application. MAIL_PROVIDER chooses the class: SMTP for a normal mail
 * account, or the HTTP API of Brevo, because many free hosts block the SMTP ports.
 */
public interface EmailTransport {

    /** @throws org.springframework.mail.MailException without addresses or contents in its message */
    void send(Email email);
}
