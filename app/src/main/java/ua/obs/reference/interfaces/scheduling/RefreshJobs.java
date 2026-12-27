package ua.obs.reference.interfaces.scheduling;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import ua.obs.reference.application.NbuRefresh;

/** Replicas may overlap: loading the same content twice changes nothing. */
@Component
@ConditionalOnProperty(name = "reference.refresh.enabled", havingValue = "true", matchIfMissing = true)
class RefreshJobs {
    private final NbuRefresh refresh;
    RefreshJobs(NbuRefresh refresh) { this.refresh = refresh; }

    @Scheduled(initialDelayString = "PT5S", fixedDelayString = "${reference.refresh.interval:PT30M}")
    void rates() { refresh.refreshRates(); }

    @Scheduled(initialDelayString = "PT5S", fixedDelayString = "${reference.refresh.interval:PT30M}")
    void directories() { refresh.refreshDirectories(); }
}
