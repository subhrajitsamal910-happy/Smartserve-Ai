package com.smartserve.serviceimpl;

import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Service;

import com.smartserve.service.RegistrationOtpEmailService;

import jakarta.mail.MessagingException;
import jakarta.mail.internet.MimeMessage;

@Service
public class RegistrationOtpEmailServiceImpl implements RegistrationOtpEmailService {
    private final JavaMailSender mailSender;

    public RegistrationOtpEmailServiceImpl(JavaMailSender mailSender) {
        this.mailSender = mailSender;
    }

    @Override
    public void sendRegistrationOtp(String email, String otp) {
        try {
            MimeMessage message = mailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(message, "UTF-8");
            helper.setTo(email);
            helper.setSubject("Smart Serve AI - Email Verification");
            helper.setText("<div style='font-family:Arial,sans-serif;max-width:560px;margin:auto;color:#1f2937'>"
                    + "<h2 style='color:#0f766e'>Smart Serve AI</h2>"
                    + "<p>Use this one-time code to verify your email address:</p>"
                    + "<p style='font-size:30px;font-weight:bold;letter-spacing:8px;color:#0f766e'>" + otp + "</p>"
                    + "<p>This code expires in 5 minutes. Do not share it with anyone.</p>"
                    + "<p>If you did not request this code, you can safely ignore this message.</p></div>", true);
            mailSender.send(message);
        } catch (MessagingException | RuntimeException exception) {
            throw new IllegalStateException("Registration email could not be delivered.", exception);
        }
    }

    @Override
    public void sendPasswordResetOtp(String email, String otp) {
        try {
            MimeMessage message = mailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(message, "UTF-8");
            helper.setTo(email);
            helper.setSubject("Smart Serve AI - Password Reset Code");
            helper.setText("<div style='font-family:Arial,sans-serif;max-width:560px;margin:auto;color:#1f2937'>"
                    + "<h2 style='color:#0f766e'>Smart Serve AI</h2>"
                    + "<p>Use this one-time code to reset your password:</p>"
                    + "<p style='font-size:30px;font-weight:bold;letter-spacing:8px;color:#0f766e'>" + otp + "</p>"
                    + "<p>This code expires in 5 minutes. Do not share it with anyone.</p>"
                    + "<p>If you did not request this code, you can safely ignore this message.</p></div>", true);
            mailSender.send(message);
        } catch (MessagingException | RuntimeException exception) {
            throw new IllegalStateException("Password reset email could not be delivered.", exception);
        }
    }
}
