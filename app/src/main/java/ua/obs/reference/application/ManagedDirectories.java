package ua.obs.reference.application;

import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ua.obs.reference.domain.DirectoryContent;
import ua.obs.reference.domain.DirectoryInfo;
import ua.obs.reference.domain.DirectorySource;
import ua.obs.reference.domain.Entry;
import ua.obs.reference.domain.ManagedDirectory;
import ua.obs.reference.domain.ReferenceProblem;

/** Whole-directory replacement by an employee already authorized by the backoffice. */
@Service
public class ManagedDirectories {
    private static final int MAX_ENTRIES = 50_000;
    private final DirectoryLoader loader;
    private final DirectoryQueries queries;
    private final ReferenceAudit audit;

    public ManagedDirectories(DirectoryLoader loader, DirectoryQueries queries, ReferenceAudit audit) {
        this.loader = loader; this.queries = queries; this.audit = audit;
    }

    @Transactional
    public DirectoryInfo replace(UUID employee, String directory, long expectedVersion, List<Entry> entries) {
        var managed = ManagedDirectory.of(directory);
        if (entries.isEmpty() || entries.size() > MAX_ENTRIES) throw ReferenceProblem.invalid("INVALID_ENTRY_COUNT");
        for (var entry : entries) if (!managed.validCode(entry.code()) || entry.name().isBlank()) throw ReferenceProblem.invalid("INVALID_ENTRY");
        long before = queries.directories().stream().filter(info -> info.code().equals(directory)).mapToLong(DirectoryInfo::version).findFirst().orElse(0);
        var result = loader.replace(DirectoryContent.of(directory, managed.title(), DirectorySource.BANK, null, entries), expectedVersion);
        if (result.version() != before) audit.replaced(employee, result);
        return result;
    }
}
