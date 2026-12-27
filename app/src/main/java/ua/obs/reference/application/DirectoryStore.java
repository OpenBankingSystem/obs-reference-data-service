package ua.obs.reference.application;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.time.Instant;
import ua.obs.reference.domain.DirectoryContent;
import ua.obs.reference.domain.DirectoryInfo;
import ua.obs.reference.domain.DirectorySource;
import ua.obs.reference.domain.Entry;

/** Port to directory persistence. Writers hold {@link #lock} until their transaction ends. */
public interface DirectoryStore {
    void lock(String directory);
    List<DirectoryInfo> all();
    Optional<DirectoryInfo> find(String directory);
    Optional<String> checksum(String directory);
    Map<String, Entry> entries(String directory);
    Map<String, Entry> entries(String directory, Set<String> codes);
    /** Ordered by code, starting after the given one. */
    List<Entry> search(String directory, String query, boolean includeInactive, String afterCode, int limit);
    void save(DirectoryContent content, String checksum, long version, Collection<Entry> changed, Instant now);
    void checked(String directory, String revision, Instant now);
    /** Creates an empty directory when it was never loaded, so that the failure is visible. */
    void failed(String directory, String name, DirectorySource source, String code);
}
