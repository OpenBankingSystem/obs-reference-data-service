package ua.obs.reference.infrastructure.builtin;

import java.io.IOException;
import java.util.List;
import java.util.Map;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;
import ua.obs.reference.application.BuiltInDirectories;
import ua.obs.reference.domain.DirectoryContent;
import ua.obs.reference.domain.DirectorySource;
import ua.obs.reference.domain.Entry;

/** Each file names the official document it was taken from. */
@Component
class JsonBuiltInDirectories implements BuiltInDirectories {
    private record Row(String code, String name, Map<String, String> attributes) { }
    private record File(String code, String name, String basis, List<Row> entries) { }
    private final JsonMapper json;
    JsonBuiltInDirectories(JsonMapper json) { this.json = json; }

    @Override public List<DirectoryContent> all() { return List.of(content("iban_countries"), content("tax_payment_codes")); }
    @Override public List<Entry> settlementParticipants() { return entries(read("settlement_participants")); }

    private DirectoryContent content(String name) {
        var file = read(name);
        return DirectoryContent.of(file.code(), file.name(), DirectorySource.BUILT_IN, null, entries(file));
    }
    private static List<Entry> entries(File file) {
        return file.entries().stream().map(row -> new Entry(row.code(), row.name(), row.attributes())).toList();
    }
    private File read(String name) {
        try (var input = new ClassPathResource("built-in/" + name + ".json").getInputStream()) { return json.readValue(input, File.class); }
        catch (IOException failure) { throw new IllegalStateException("Built-in directory missing: " + name, failure); }
    }
}
