package com.bagsgraphics.hmd.notification;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;

import com.bagsgraphics.hmd.common.AppProperties;

@Configuration
public class EmailSenders {

    private static final Logger log = LoggerFactory.getLogger(EmailSenders.class);

    /** Development default: prints the email to the log instead of sending it. */
    @Bean
    @ConditionalOnProperty(name = "app.mail.mode", havingValue = "console")
    EmailSender consoleEmailSender() {
        log.warn("MAIL_MODE=console: emails, including password-reset and sign-up links, are written to the log. Development only.");
        return (to, subject, body) -> log.info("EMAIL to={} subject={}\n{}", to, subject, body);
    }

    @Bean
    @ConditionalOnProperty(name = "app.mail.mode", havingValue = "smtp", matchIfMissing = true)
    EmailSender smtpEmailSender(JavaMailSender mailSender, AppProperties props) {
        return (to, subject, body) -> {
            SimpleMailMessage msg = new SimpleMailMessage();
            msg.setFrom(props.mail().from());
            msg.setTo(to);
            msg.setSubject(subject);
            msg.setText(body);
            mailSender.send(msg);
        };
    }
}
