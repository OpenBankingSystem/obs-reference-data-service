package ua.obs.reference.application;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import ua.obs.reference.domain.OfficialRate;

/** Port to rate persistence. */
public interface RateStore {
    Set<LocalDate> loadedDates(LocalDate from, LocalDate to);
    Optional<LocalDate> latest(LocalDate from, LocalDate to);
    List<OfficialRate> on(LocalDate date);
    /** Replaces the whole day. */
    void save(LocalDate date, List<OfficialRate> rates, Instant now);
}
