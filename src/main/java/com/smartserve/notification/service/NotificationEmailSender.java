package com.smartserve.notification.service;

import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Service;

import jakarta.mail.MessagingException;
import jakarta.mail.internet.MimeMessage;

@Service
public class NotificationEmailSender {
    private final JavaMailSender mailSender;

    public NotificationEmailSender(JavaMailSender mailSender) {
        this.mailSender = mailSender;
    }

    public void send(String recipient, String subject, String body) {
        try {
            MimeMessage message = mailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(message, "UTF-8");
            helper.setTo(recipient);
            helper.setSubject(subject);
            helper.setText("Hello,\n\n" + body + "\n\nRegards,\nSmart Serve AI", false);
            mailSender.send(message);
        } catch (MessagingException | RuntimeException exception) {
            throw new IllegalStateException("Notification email delivery failed.", exception);
        }
    }
}
