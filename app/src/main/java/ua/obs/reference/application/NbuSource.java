package ua.obs.reference.application;

import java.time.LocalDate;
import java.util.List;
import ua.obs.reference.domain.Entry;
import ua.obs.reference.domain.OfficialRate;

/** Port to the National Bank adapter. Failures are {@link ua.obs.reference.domain.ReferenceProblem}. */
public interface NbuSource {
    record Listed(String code, String name, String revision) { }
    boolean configured();
    /** Empty when the day is not published yet. */
    List<OfficialRate> rates(LocalDate date);
    List<Listed> directories();
    List<Entry> entries(String directory);
}
