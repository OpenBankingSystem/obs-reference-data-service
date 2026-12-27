package ua.obs.reference.domain;

import java.util.Collections;
import java.util.Map;
import java.util.TreeMap;

public record Entry(String code, String name, Map<String, String> attributes, boolean active) {
    public Entry {
        if (code == null || code.isBlank() || code.length() > 200 || code.codePoints().anyMatch(Character::isISOControl)
                || name == null || name.length() > 4000 || attributes == null) throw ReferenceProblem.invalid("INVALID_ENTRY");
        attributes = Collections.unmodifiableMap(new TreeMap<>(attributes));
    }
    public Entry(String code, String name, Map<String, String> attributes) { this(code, name, attributes, true); }

    public boolean sameContent(Entry other) { return name.equals(other.name) && attributes.equals(other.attributes); }
}
