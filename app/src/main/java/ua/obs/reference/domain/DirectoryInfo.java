package ua.obs.reference.domain;

import java.time.Instant;

public record DirectoryInfo(String code, String name, DirectorySource source, String revision, long version, int activeEntries,
        Instant checkedAt, Instant changedAt, String lastError) { }
