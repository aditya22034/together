package com.together.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("app.email")
public record EmailSettings(boolean required, String apiKey, String sender, String supportAddress) {
    public EmailSettings {
        if (required && (apiKey.isBlank() || sender.isBlank() || supportAddress.isBlank())) {
            throw new IllegalArgumentException("Email verification requires RESEND_API_KEY, EMAIL_SENDER and SUPPORT_EMAIL.");
        }
    }

    public boolean enabled() { return !apiKey.isBlank() && !sender.isBlank(); }
}
