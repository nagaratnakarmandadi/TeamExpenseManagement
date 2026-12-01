package com.vcube.teamexpensemanager.serviceImpl;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;

import jakarta.mail.internet.MimeMessage;

/**
 * Dispatches transactional HTML emails asynchronously when app.mail.enabled=true.
 * Falls back to structured log previews in local/CI environments without SMTP.
 */
@Component
public class AsyncMailDispatcher {

    private static final Logger log = LoggerFactory.getLogger(AsyncMailDispatcher.class);

    private final ObjectProvider<JavaMailSender> mailSenderProvider;

    @Value("${app.mail.enabled:false}")
    private boolean mailEnabled;

    @Value("${app.mail.from:no-reply@teamexpensemanager.local}")
    private String fromAddress;

    public AsyncMailDispatcher(ObjectProvider<JavaMailSender> mailSenderProvider) {
        this.mailSenderProvider = mailSenderProvider;
    }

    @Async
    public void dispatchHtml(String to, String subject, String htmlBody) {
        if (to == null || to.isBlank()) {
            return;
        }
        JavaMailSender mailSender = mailSenderProvider.getIfAvailable();
        if (!mailEnabled || mailSender == null) {
            log.info("Mail delivery skipped (app.mail.enabled={}): to={}, subject={}", mailEnabled, to, subject);
            return;
        }

        try {
            MimeMessage message = mailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(message, "UTF-8");
            helper.setFrom(fromAddress);
            helper.setTo(to);
            helper.setSubject(subject);
            helper.setText(htmlBody, true);
            mailSender.send(message);
            log.info("Transactional email sent: to={}, subject={}", to, subject);
        } catch (Exception ex) {
            log.error("Failed to send email to={} subject={}: {}", to, subject, ex.getMessage());
        }
    }
}
