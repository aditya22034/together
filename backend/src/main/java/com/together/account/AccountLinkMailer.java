package com.together.account;

import com.together.config.AppSettings;
import com.together.config.EmailSettings;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;
import tools.jackson.databind.json.JsonMapper;

@Component
class AccountLinkMailer {
    private static final Logger LOG = LoggerFactory.getLogger(AccountLinkMailer.class);
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(6)).build();
    private final EmailSettings email;
    private final AppSettings app;
    private final JsonMapper json;

    AccountLinkMailer(EmailSettings email, AppSettings app, JsonMapper json) {
        this.email = email;
        this.app = app;
        this.json = json;
    }

    @Async("accountEmailExecutor")
    @TransactionalEventListener
    public void send(Link event) {
        boolean verify = event.purpose() == AccountLifecycleApi.Purpose.VERIFY;
        String link = app.origin() + (verify ? "/verify-email#" : "/reset-password#") + event.token();
        String subject = verify ? "Verify your Together email" : "Reset your Together password";
        String message = subject + " using this one-time link. If you did not request this, ignore this email.\n\n" + link;
        try {
            String payload = json.writeValueAsString(Map.of("from", email.sender(), "to", List.of(event.address()),
                    "subject", subject, "text", message));
            var request = HttpRequest.newBuilder(URI.create("https://api.resend.com/emails"))
                    .timeout(Duration.ofSeconds(12))
                    .header("Authorization", "Bearer " + email.apiKey()).header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(payload)).build();
            int status = http.send(request, HttpResponse.BodyHandlers.discarding()).statusCode();
            if (status < 200 || status >= 300) LOG.warn("Account email provider returned status {}", status);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
        } catch (Exception ex) {
            LOG.warn("Account email delivery failed ({})", ex.getClass().getSimpleName());
        }
    }

    record Link(String address, String token, AccountLifecycleApi.Purpose purpose) {}
}
