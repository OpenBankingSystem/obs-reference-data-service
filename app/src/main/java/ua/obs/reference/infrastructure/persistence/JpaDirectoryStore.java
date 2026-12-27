package ua.obs.reference.infrastructure.persistence;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Component;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;
import ua.obs.reference.application.DirectoryStore;
import ua.obs.reference.domain.DirectoryContent;
import ua.obs.reference.domain.DirectoryInfo;
import ua.obs.reference.domain.DirectorySource;
import ua.obs.reference.domain.Entry;

@Component
class JpaDirectoryStore implements DirectoryStore {
    private static final TypeReference<Map<String, String>> ATTRIBUTES = new TypeReference<>() { };
    private final DirectoryJpaRepository directories;
    private final EntryJpaRepository entries;
    private final JsonMapper json;

    JpaDirectoryStore(DirectoryJpaRepository directories, EntryJpaRepository entries, JsonMapper json) {
        this.directories = directories; this.entries = entries; this.json = json;
    }

    @Override public void lock(String directory) { directories.lock(directory); }
    @Override public List<DirectoryInfo> all() { return directories.findAll(Sort.by("code")).stream().map(DirectoryEntity::info).toList(); }
    @Override public Optional<DirectoryInfo> find(String directory) { return directories.findById(directory).map(DirectoryEntity::info); }
    @Override public Optional<String> checksum(String directory) { return directories.findById(directory).map(DirectoryEntity::checksum); }
    @Override public Map<String, Entry> entries(String directory) { return byCode(entries.all(directory)); }
    @Override public Map<String, Entry> entries(String directory, Set<String> codes) { return byCode(entries.some(directory, codes)); }
    @Override public List<Entry> search(String directory, String query, boolean includeInactive, String after, int limit) {
        return entries.search(directory, query, includeInactive, after, limit).stream().map(this::entry).toList();
    }

    @Override public void save(DirectoryContent content, String checksum, long version, Collection<Entry> changed, Instant now) {
        var directory = directories.findById(content.code()).orElseGet(() -> new DirectoryEntity(content.code(), content.name(), content.source()));
        directory.changed(content, checksum, version, now);
        directories.saveAndFlush(directory);
        if (!changed.isEmpty()) entries.upsert(content.code(), version, json.writeValueAsString(changed));
    }
    @Override public void checked(String directory, String revision, Instant now) {
        directories.findById(directory).ifPresent(found -> { found.checked(revision, now); directories.save(found); });
    }
    @Override public void failed(String directory, String name, DirectorySource source, String code) {
        var found = directories.findById(directory).orElseGet(() -> new DirectoryEntity(directory, name, source));
        found.failed(code);
        directories.save(found);
    }

    private Map<String, Entry> byCode(List<EntryEntity> rows) {
        return rows.stream().map(this::entry).collect(Collectors.toMap(Entry::code, Function.identity()));
    }
    private Entry entry(EntryEntity row) { return new Entry(row.code(), row.name(), json.readValue(row.attributes(), ATTRIBUTES), row.active()); }
}
