package ua.obs.reference.infrastructure.persistence;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.springframework.stereotype.Component;
import ua.obs.reference.application.RateStore;
import ua.obs.reference.domain.OfficialRate;

@Component
class JpaRateStore implements RateStore {
    private final RateJpaRepository rates;
    JpaRateStore(RateJpaRepository rates) { this.rates = rates; }

    @Override public Set<LocalDate> loadedDates(LocalDate from, LocalDate to) { return rates.dates(from, to); }
    @Override public Optional<LocalDate> latest(LocalDate from, LocalDate to) { return rates.latest(from, to); }
    @Override public List<OfficialRate> on(LocalDate date) { return rates.on(date).stream().map(RateEntity::rate).toList(); }
    @Override public void save(LocalDate date, List<OfficialRate> day, Instant now) {
        rates.lock(date);
        rates.clear(date);
        rates.saveAllAndFlush(day.stream().map(rate -> new RateEntity(date, rate, now)).toList());
    }
}
