package ua.obs.reference.domain;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Collection;
import java.util.Collections;
import java.util.HexFormat;
import java.util.SortedMap;
import java.util.TreeMap;

/** Complete new content of a directory. */
public record DirectoryContent(String code, String name, DirectorySource source, String revision, SortedMap<String, Entry> entries) {
    /** Smaller directories change by large shares legitimately. */
    private static final int GUARDED_SIZE = 20;

    public DirectoryContent {
        if (code == null || !code.matches("[a-z0-9_]{2,40}") || name == null || name.isBlank() || source == null
                || (revision != null && revision.length() > 100)) throw ReferenceProblem.invalid("INVALID_DIRECTORY");
        entries = Collections.unmodifiableSortedMap(new TreeMap<>(entries));
    }

    public static DirectoryContent of(String code, String name, DirectorySource source, String revision, Collection<Entry> entries) {
        var byCode = new TreeMap<String, Entry>();
        for (var entry : entries) if (byCode.put(entry.code(), entry) != null) throw ReferenceProblem.invalid("DUPLICATE_ENTRY_CODE");
        return new DirectoryContent(code, name, source, revision, byCode);
    }

    /** A truncated download must not deactivate codes that documents rely on. */
    public void requirePlausibleAfter(int activeEntries) {
        if ((entries.isEmpty() && activeEntries > 0) || (activeEntries >= GUARDED_SIZE && entries.size() * 2 < activeEntries))
            throw new ReferenceProblem(ReferenceProblem.Kind.REJECTED, "SUSPICIOUS_SHRINK");
    }

    /** Independent of the order in which the source lists entries. */
    public String checksum() {
        try {
            var bytes = new ByteArrayOutputStream();
            var out = new DataOutputStream(bytes);
            text(out, name);
            for (var entry : entries.values()) {
                text(out, entry.code());
                text(out, entry.name());
                out.writeInt(entry.attributes().size());
                for (var attribute : entry.attributes().entrySet()) { text(out, attribute.getKey()); text(out, attribute.getValue()); }
            }
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes.toByteArray()));
        } catch (IOException | NoSuchAlgorithmException impossible) { throw new IllegalStateException(impossible); }
    }

    private static void text(DataOutputStream out, String value) throws IOException {
        var bytes = value.getBytes(StandardCharsets.UTF_8);
        out.writeInt(bytes.length);
        out.write(bytes);
    }
}
