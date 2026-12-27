package ua.obs.reference.application;

import java.time.Clock;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import ua.obs.reference.domain.DirectoryContent;
import ua.obs.reference.domain.DirectoryInfo;
import ua.obs.reference.domain.DirectorySource;
import ua.obs.reference.domain.Entry;
import ua.obs.reference.domain.ReferenceProblem;

/** Keeps rates and directories close to the National Bank. A failure never touches the last good data. */
@Service
public class NbuRefresh {
    private static final Logger LOG = LoggerFactory.getLogger(NbuRefresh.class);
    private static final String BANKS = "banks";
    /** Next day's rates are published in the afternoon, before a weekend for Monday. */
    private static final int DAYS_AHEAD = 3;
    private static final Duration RECHECK = Duration.ofHours(24);
    private static final Duration RECHECK_WITHOUT_REVISION = Duration.ofHours(6);
    private final NbuSource source;
    private final BuiltInDirectories builtIn;
    private final DirectoryLoader loader;
    private final DirectoryQueries queries;
    private final OfficialRates rates;
    private final RefreshProperties properties;
    private final Clock clock;

    public NbuRefresh(NbuSource source, BuiltInDirectories builtIn, DirectoryLoader loader, DirectoryQueries queries,
            OfficialRates rates, RefreshProperties properties, Clock clock) {
        this.source = source; this.builtIn = builtIn; this.loader = loader; this.queries = queries;
        this.rates = rates; this.properties = properties; this.clock = clock;
    }

    /** Today and the following days are always asked again; missing earlier days are filled in once. */
    public void refreshRates() {
        if (!source.configured()) return;
        var today = rates.today();
        var from = today.minusDays(properties.rateHistoryDays());
        var loaded = rates.loadedDates(from, today);
        for (var date = today.plusDays(DAYS_AHEAD); !date.isBefore(from); date = date.minusDays(1)) {
            if (date.isBefore(today) && loaded.contains(date)) continue;
            try { rates.record(date, source.rates(date)); }
            catch (ReferenceProblem problem) {
                LOG.warn("Official rates for {} not refreshed: {}", date, problem.code());
                if (problem.kind() == ReferenceProblem.Kind.SOURCE_UNAVAILABLE) return;
            }
        }
    }

    public void refreshDirectories() {
        if (!source.configured()) return;
        List<NbuSource.Listed> listed;
        try { listed = source.directories(); }
        catch (ReferenceProblem problem) { LOG.warn("Directories not refreshed: {}", problem.code()); return; }
        var known = queries.directories().stream().collect(Collectors.toMap(DirectoryInfo::code, Function.identity()));
        int failures = 0;
        for (var directory : listed) {
            if (!due(directory, known.get(directory.code()))) continue;
            try { loader.load(DirectoryContent.of(directory.code(), directory.name(), DirectorySource.NBU, directory.revision(), entries(directory.code()))); }
            catch (ReferenceProblem problem) {
                loader.failed(directory.code(), directory.name(), DirectorySource.NBU, problem.code());
                LOG.warn("Directory {} not refreshed: {}", directory.code(), problem.code());
                // One broken directory must not stop the others, an unreachable source must.
                if (problem.kind() == ReferenceProblem.Kind.SOURCE_UNAVAILABLE && ++failures == 3) return;
            }
        }
    }

    private boolean due(NbuSource.Listed listed, DirectoryInfo known) {
        if (known == null || known.checkedAt() == null || known.lastError() != null) return true;
        var recheck = listed.revision() == null ? RECHECK_WITHOUT_REVISION : RECHECK;
        return listed.revision() != null && !listed.revision().equals(known.revision()) || !known.checkedAt().plus(recheck).isAfter(clock.instant());
    }

    private Collection<Entry> entries(String directory) {
        var entries = new ArrayList<>(source.entries(directory));
        if (!BANKS.equals(directory)) return entries;
        var codes = entries.stream().map(Entry::code).collect(Collectors.toCollection(HashSet::new));
        for (var participant : builtIn.settlementParticipants()) if (codes.add(participant.code())) entries.add(participant);
        return entries;
    }
}
