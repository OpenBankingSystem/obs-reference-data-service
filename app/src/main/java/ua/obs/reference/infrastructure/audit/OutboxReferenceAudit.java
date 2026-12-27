package ua.obs.reference.infrastructure.audit;

import com.google.protobuf.InvalidProtocolBufferException;
import com.google.protobuf.Timestamp;
import com.google.protobuf.util.JsonFormat;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.temporal.ChronoUnit;
import java.util.UUID;
import org.springframework.stereotype.Component;
import ua.obs.audit.api.v1.*;
import ua.obs.messaging.AuditOutboxStore;
import ua.obs.reference.application.ReferenceAudit;
import ua.obs.reference.domain.DirectoryInfo;

/** Who replaced which directory; the entries themselves are not copied into the audit. */
@Component
class OutboxReferenceAudit implements ReferenceAudit {
    private static final SecureRandom RANDOM = new SecureRandom();
    private final AuditOutboxStore outbox;
    private final Clock clock;
    OutboxReferenceAudit(AuditOutboxStore outbox, Clock clock) { this.outbox = outbox; this.clock = clock; }

    @Override public void replaced(UUID employee, DirectoryInfo directory) {
        var now = clock.instant().truncatedTo(ChronoUnit.MICROS);
        var id = new UUID((now.toEpochMilli() << 16) | 0x7000L | RANDOM.nextInt(4096), (RANDOM.nextLong() & 0x3fffffffffffffffL) | 0x8000000000000000L);
        var event = AuditEvent.newBuilder().setSchemaVersion(1).setEventId(id.toString())
                .setOccurredAt(Timestamp.newBuilder().setSeconds(now.getEpochSecond()).setNanos(now.getNano()))
                .setSource("obs-reference-data-service").setAction("REFERENCE_DIRECTORY_REPLACED")
                .setOperation(AuditOperation.AUDIT_OPERATION_UPDATE).setOutcome(AuditOutcome.AUDIT_OUTCOME_SUCCESS)
                .setActor(AuditActor.newBuilder().setType(AuditActorType.AUDIT_ACTOR_TYPE_EMPLOYEE).setId(employee.toString()))
                .setAccess(AuditAccess.newBuilder().setChannel(AuditChannel.AUDIT_CHANNEL_BACKOFFICE))
                .setResource(AuditResource.newBuilder().setType("REFERENCE_DIRECTORY").setId(directory.code()).setRevision(directory.version()))
                .putAttributes("reference.entries", Integer.toString(directory.activeEntries())).build();
        try { outbox.append(id, employee.toString(), JsonFormat.printer().omittingInsignificantWhitespace().print(event)); }
        catch (InvalidProtocolBufferException failure) { throw new IllegalStateException("AUDIT_SERIALIZATION_FAILED", failure); }
    }
}
