package com.iiitbasar.placement;

import jakarta.mail.internet.MimeMessage;
import org.springframework.boot.test.context.TestComponent;
import org.springframework.mail.MailSendException;
import org.springframework.mail.javamail.JavaMailSenderImpl;

import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;

/** Replaces the real mail sender in all API tests, so no test can send an email. */
@TestComponent
class FakeMailSender extends JavaMailSenderImpl {

    final BlockingQueue<MimeMessage> sent = new LinkedBlockingQueue<>();
    volatile boolean failing;

    @Override
    protected void doSend(MimeMessage[] messages, Object[] originals) {
        if (failing) {
            throw new MailSendException("refused <private@example.com>");
        }
        sent.add(messages[0]);
    }
}
