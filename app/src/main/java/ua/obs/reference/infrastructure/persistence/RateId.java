package ua.obs.reference.infrastructure.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import java.io.Serializable;
import java.time.LocalDate;

@Embeddable
public record RateId(@Column(name = "rate_date") LocalDate date, @Column(length = 3) String currency) implements Serializable { }
