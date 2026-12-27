package ua.obs.reference.application;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("reference.refresh")
public record RefreshProperties(int rateHistoryDays) {
    public RefreshProperties {
        if (rateHistoryDays < 0 || rateHistoryDays > 3660) throw new IllegalArgumentException("reference.refresh.rate-history-days must be 0..3660");
    }
}
