package ua.obs.reference.infrastructure.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import java.io.Serializable;

@Embeddable
public record EntryId(@Column(name = "directory_code", length = 40) String directory, @Column(name = "entry_code", length = 200) String code)
        implements Serializable { }
