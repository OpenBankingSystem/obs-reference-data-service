package ua.obs.reference.infrastructure.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import org.hibernate.annotations.Immutable;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/** Read model; {@link EntryJpaRepository#upsert} writes whole batches. */
@Entity
@Immutable
@Table(name = "directory_entries", schema = "reference")
public class EntryEntity {
    @EmbeddedId private EntryId id;
    @Column(nullable = false, columnDefinition = "text") private String name;
    @JdbcTypeCode(SqlTypes.JSON) @Column(nullable = false, columnDefinition = "jsonb") private String attributes;
    @Column(nullable = false) private boolean active;
    @Column(name = "changed_version", nullable = false) private long changedVersion;

    protected EntryEntity() { }
    String code() { return id.code(); }
    String name() { return name; }
    String attributes() { return attributes; }
    boolean active() { return active; }
}
