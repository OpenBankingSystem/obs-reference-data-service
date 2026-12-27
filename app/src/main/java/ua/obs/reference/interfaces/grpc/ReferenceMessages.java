package ua.obs.reference.interfaces.grpc;

import com.google.protobuf.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.UUID;
import ua.obs.reference.api.v1.DirectoryInfo;
import ua.obs.reference.api.v1.DirectorySource;
import ua.obs.reference.api.v1.Entry;
import ua.obs.reference.domain.ReferenceProblem;

final class ReferenceMessages {
    private ReferenceMessages() { }

    static DirectoryInfo directory(ua.obs.reference.domain.DirectoryInfo value) {
        var result = DirectoryInfo.newBuilder().setCode(value.code()).setName(value.name())
                .setSource(DirectorySource.valueOf("DIRECTORY_SOURCE_" + value.source().name()))
                .setVersion(value.version()).setActiveEntries(value.activeEntries());
        if (value.checkedAt() != null) result.setCheckedAt(timestamp(value.checkedAt()));
        if (value.changedAt() != null) result.setChangedAt(timestamp(value.changedAt()));
        if (value.lastError() != null) result.setLastError(value.lastError());
        return result.build();
    }
    static Entry entry(ua.obs.reference.domain.Entry value) {
        return Entry.newBuilder().setCode(value.code()).setName(value.name()).putAllAttributes(value.attributes()).setActive(value.active()).build();
    }
    static LocalDate date(String value) {
        try {
            var date = LocalDate.parse(value);
            if (date.toString().equals(value) && date.getYear() >= 1996 && date.getYear() <= 2200) return date;
        } catch (DateTimeParseException malformed) { /* reported below */ }
        throw ReferenceProblem.invalid("INVALID_DATE");
    }
    static UUID uuid(String value) {
        try {
            var id = UUID.fromString(value);
            if (id.toString().equals(value) && id.variant() == 2) return id;
        } catch (IllegalArgumentException malformed) { /* reported below */ }
        throw ReferenceProblem.invalid("INVALID_EMPLOYEE_ID");
    }
    private static Timestamp timestamp(Instant value) {
        return Timestamp.newBuilder().setSeconds(value.getEpochSecond()).setNanos(value.getNano()).build();
    }
}
