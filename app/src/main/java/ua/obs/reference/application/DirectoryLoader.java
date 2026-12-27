package ua.obs.reference.application;

import java.time.Clock;
import java.util.ArrayList;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ua.obs.reference.domain.DirectoryContent;
import ua.obs.reference.domain.DirectoryInfo;
import ua.obs.reference.domain.DirectorySource;
import ua.obs.reference.domain.Entry;
import ua.obs.reference.domain.ReferenceProblem;

/** Applies a complete new content. The version changes only together with the content, so concurrent replicas agree. */
@Service
@Transactional
public class DirectoryLoader {
    private final DirectoryStore store;
    private final Clock clock;

    public DirectoryLoader(DirectoryStore store, Clock clock) { this.store = store; this.clock = clock; }

    /** Refresh from a source. */
    public DirectoryInfo load(DirectoryContent content) { return apply(content, null); }

    /** Replace by an employee who edited the given version. */
    public DirectoryInfo replace(DirectoryContent content, long expectedVersion) { return apply(content, expectedVersion); }

    public void failed(String directory, String name, DirectorySource source, String code) {
        store.lock(directory);
        store.failed(directory, name, source, code);
    }

    private DirectoryInfo apply(DirectoryContent content, Long expectedVersion) {
        store.lock(content.code());
        var current = store.find(content.code());
        long version = current.map(DirectoryInfo::version).orElse(0L);
        if (current.isPresent() && current.get().source() != content.source())
            throw new ReferenceProblem(ReferenceProblem.Kind.REJECTED, "DIRECTORY_SOURCE_MISMATCH");
        var checksum = content.checksum();
        var now = clock.instant();
        // Repeating an applied replacement is harmless, whatever version it was based on.
        if (version > 0 && store.checksum(content.code()).filter(checksum::equals).isPresent()) {
            store.checked(content.code(), content.revision(), now);
            return store.find(content.code()).orElseThrow();
        }
        if (expectedVersion != null && expectedVersion != version) throw new ReferenceProblem(ReferenceProblem.Kind.CONFLICT, "VERSION_CONFLICT");
        if (expectedVersion == null) content.requirePlausibleAfter(current.map(DirectoryInfo::activeEntries).orElse(0));
        var stored = store.entries(content.code());
        var changed = new ArrayList<Entry>();
        for (var entry : content.entries().values()) {
            var previous = stored.get(entry.code());
            if (previous == null || !previous.active() || !previous.sameContent(entry)) changed.add(entry);
        }
        for (var previous : stored.values()) if (previous.active() && !content.entries().containsKey(previous.code()))
            changed.add(new Entry(previous.code(), previous.name(), previous.attributes(), false));
        store.save(content, checksum, version + 1, changed, now);
        return store.find(content.code()).orElseThrow();
    }
}
