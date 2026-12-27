package ua.obs.reference.infrastructure.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import ua.obs.reference.domain.DirectoryContent;
import ua.obs.reference.domain.DirectoryInfo;
import ua.obs.reference.domain.DirectorySource;

@Entity
@Table(name = "directories", schema = "reference")
public class DirectoryEntity {
    @Id @Column(name = "directory_code", length = 40) private String code;
    @Column(nullable = false, columnDefinition = "text") private String name;
    @Enumerated(EnumType.STRING) @Column(nullable = false, length = 8) private DirectorySource source;
    @Column(name = "source_revision", length = 100) private String revision;
    @Column(nullable = false) private long version;
    @Column(length = 64) private String checksum;
    @Column(name = "active_entries", nullable = false) private int activeEntries;
    @Column(name = "checked_at") private Instant checkedAt;
    @Column(name = "changed_at") private Instant changedAt;
    @Column(name = "last_error", length = 64) private String lastError;

    protected DirectoryEntity() { }
    DirectoryEntity(String code, String name, DirectorySource source) { this.code = code; this.name = name; this.source = source; }

    void changed(DirectoryContent content, String checksum, long version, Instant now) {
        name = content.name(); this.checksum = checksum; this.version = version; activeEntries = content.entries().size();
        changedAt = now; checked(content.revision(), now);
    }
    void checked(String revision, Instant now) { this.revision = revision; checkedAt = now; lastError = null; }
    void failed(String error) { lastError = error; }
    String checksum() { return checksum; }
    DirectoryInfo info() { return new DirectoryInfo(code, name, source, revision, version, activeEntries, checkedAt, changedAt, lastError); }
}
