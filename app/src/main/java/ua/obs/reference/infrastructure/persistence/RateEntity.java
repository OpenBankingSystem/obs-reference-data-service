package ua.obs.reference.infrastructure.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import ua.obs.reference.domain.OfficialRate;

@Entity
@Table(name = "official_rates", schema = "reference")
public class RateEntity {
    @EmbeddedId private RateId id;
    @Column(name = "numeric_code", nullable = false, length = 3) private String numericCode;
    @Column(nullable = false, columnDefinition = "text") private String name;
    @Column(name = "uah_per_unit", nullable = false, precision = 30, scale = 15) private BigDecimal uahPerUnit;
    @Column(name = "recorded_at", nullable = false) private Instant recordedAt;

    protected RateEntity() { }
    RateEntity(LocalDate date, OfficialRate rate, Instant now) {
        id = new RateId(date, rate.currency()); numericCode = rate.numericCode(); name = rate.name(); uahPerUnit = rate.uahPerUnit(); recordedAt = now;
    }
    OfficialRate rate() {
        var value = uahPerUnit.stripTrailingZeros();
        return new OfficialRate(id.currency(), numericCode, name, value.scale() < 0 ? value.setScale(0) : value);
    }
}
