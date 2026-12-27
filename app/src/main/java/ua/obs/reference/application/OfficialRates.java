package ua.obs.reference.application;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ua.obs.reference.domain.OfficialRate;
import ua.obs.reference.domain.ReferenceProblem;

@Service
@Transactional
public class OfficialRates {
    public record Day(LocalDate date, List<OfficialRate> rates) { }
    /** Covers long weekends; an older rate would hide a broken refresh. */
    private static final int MAX_AGE_DAYS = 10;
    private static final ZoneId KYIV = ZoneId.of("Europe/Kyiv");
    private static final Logger LOG = LoggerFactory.getLogger(OfficialRates.class);
    private final RateStore store;
    private final Clock clock;

    public OfficialRates(RateStore store, Clock clock) { this.store = store; this.clock = clock; }

    public LocalDate today() { return LocalDate.now(clock.withZone(KYIV)); }

    /** Rates in force on the day: those set for it or for the nearest earlier day. Unknown currencies are simply absent. */
    @Transactional(readOnly = true)
    public Day inForce(LocalDate requested, Set<String> currencies) {
        var day = requested == null ? today() : requested;
        var date = store.latest(day.minusDays(MAX_AGE_DAYS), day)
                .orElseThrow(() -> new ReferenceProblem(ReferenceProblem.Kind.NOT_FOUND, "RATES_NOT_AVAILABLE"));
        var rates = new ArrayList<>(store.on(date));
        rates.removeIf(rate -> rate.currency().equals(OfficialRate.HRYVNIA.currency()));
        rates.add(OfficialRate.HRYVNIA);
        if (!currencies.isEmpty()) rates.removeIf(rate -> !currencies.contains(rate.currency()));
        rates.sort(Comparator.comparing(OfficialRate::currency));
        return new Day(date, List.copyOf(rates));
    }

    @Transactional(readOnly = true)
    public Set<LocalDate> loadedDates(LocalDate from, LocalDate to) { return store.loadedDates(from, to); }

    /** The National Bank can correct a published day; the correction replaces it as a whole. */
    public void record(LocalDate date, List<OfficialRate> rates) {
        if (rates.isEmpty()) return;
        var previous = store.on(date);
        if (new HashSet<>(previous).equals(new HashSet<>(rates))) return;
        if (!previous.isEmpty()) {
            if (rates.size() * 2 < previous.size()) throw new ReferenceProblem(ReferenceProblem.Kind.REJECTED, "SUSPICIOUS_SHRINK");
            LOG.warn("Official rates for {} were corrected by the source", date);
        }
        store.save(date, rates, clock.instant());
    }
}
