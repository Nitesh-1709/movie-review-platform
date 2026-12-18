package app.frameline.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Component;

/** Sends plain-text email through the configured SMTP server. Without one (local development) the message is only logged. */
@Component
public class Mailer {
    private static final Logger log = LoggerFactory.getLogger(Mailer.class);
    private final ObjectProvider<JavaMailSender> sender;
    private final String from;

    public Mailer(ObjectProvider<JavaMailSender> sender, @Value("${frameline.mail.from:}") String from) {
        this.sender = sender;
        this.from = from;
    }

    public void send(String to, String subject, String body) {
        JavaMailSender s = sender.getIfAvailable();
        if (s == null || from.isBlank()) {
            log.warn("Mail is not configured; would have sent to {}: {} -- {}", to, subject, body.replace('\n', ' '));
            return;
        }
        SimpleMailMessage m = new SimpleMailMessage();
        m.setFrom(from);
        m.setTo(to);
        m.setSubject(subject);
        m.setText(body);
        try {
            s.send(m);
        } catch (RuntimeException ex) {
            log.error("Could not send mail to {}: {}", to, ex.getMessage());
        }
    }
}
