package ru.medanalytics.account;

import lombok.extern.log4j.Log4j2;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.mail.MailException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.scheduling.annotation.Async;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

@Component
@Log4j2
public class VerificationMail {
    private final JavaMailSender mail;
    private final String frontendUrl;
    private final String from;

    public VerificationMail(
            JavaMailSender mail,
            @Value("${app.account.frontend-url}") String frontendUrl,
            @Value("${app.account.mail-from}") String from
    ) {
        this.mail = mail;
        this.frontendUrl = removeTrailingSlashes(frontendUrl);
        this.from = from;
    }

    private static String removeTrailingSlashes(String url) {
        int end = url.length();
        while (end > 0 && url.charAt(end - 1) == '/') {
            end--;
        }
        return url.substring(0, end);
    }

    @Async
    @TransactionalEventListener
    public void send(Send event) {
        var message = new SimpleMailMessage();
        message.setFrom(from);
        message.setTo(event.recipient());
        message.setSubject("МедАналитика — подтверждение email");
        message.setText("""
            Подтверди адрес по ссылке:
            %s/#verify-email?token=%s

            Ссылка действует 24 часа и используется один раз.
            """.formatted(frontendUrl, event.token()));

        try {
            mail.send(message);
        } catch (MailException ex) {
            // Не пишем в лог адрес, токен и содержимое письма.
            log.warn("Verification email delivery failed: {}",
                    ex.getClass().getSimpleName());
        }
    }

    public record Send(String recipient, String token) {}

    @Configuration
    @EnableAsync
    static class AsyncConfig {}
}