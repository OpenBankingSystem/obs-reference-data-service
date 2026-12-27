package ua.obs.reference.application;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ua.obs.reference.domain.DirectoryInfo;
import ua.obs.reference.domain.Entry;
import ua.obs.reference.domain.ReferenceProblem;

@Service
@Transactional(readOnly = true)
public class DirectoryQueries {
    public record Key(String directory, String code) { }
    public enum Status { FOUND, NOT_FOUND, UNAVAILABLE }
    public record Lookup(Key key, Status status, Entry entry) { }
    public record Page(List<Entry> entries, String next, long version) { }
    private final DirectoryStore store;

    public DirectoryQueries(DirectoryStore store) { this.store = store; }

    public List<DirectoryInfo> directories() { return store.all(); }

    public Page entries(String directory, String query, boolean includeInactive, String after, int size) {
        if (size < 1 || size > 500 || query.length() > 100 || after.length() > 200) throw ReferenceProblem.invalid("INVALID_PAGE");
        var info = store.find(directory).filter(found -> found.version() > 0)
                .orElseThrow(() -> new ReferenceProblem(ReferenceProblem.Kind.NOT_FOUND, "DIRECTORY_NOT_AVAILABLE"));
        var found = store.search(directory, query.strip(), includeInactive, after, size + 1);
        boolean more = found.size() > size;
        var page = more ? found.subList(0, size) : found;
        return new Page(List.copyOf(page), more ? page.getLast().code() : "", info.version());
    }

    /** "Not in the directory" and "the directory is not loaded" are different answers: only the first proves anything. */
    public List<Lookup> lookup(List<Key> keys) {
        if (keys.isEmpty() || keys.size() > 100) throw ReferenceProblem.invalid("INVALID_KEY_COUNT");
        Map<String, Set<String>> requested = new HashMap<>();
        for (var key : keys) requested.computeIfAbsent(key.directory(), directory -> new HashSet<>()).add(key.code());
        Map<String, Map<String, Entry>> found = new HashMap<>();
        requested.forEach((directory, codes) -> {
            if (store.find(directory).filter(info -> info.version() > 0).isPresent()) found.put(directory, store.entries(directory, codes));
        });
        var results = new ArrayList<Lookup>();
        for (var key : keys) {
            var entries = found.get(key.directory());
            var entry = entries == null ? null : entries.get(key.code());
            results.add(new Lookup(key, entries == null ? Status.UNAVAILABLE : entry == null ? Status.NOT_FOUND : Status.FOUND, entry));
        }
        return results;
    }
}
