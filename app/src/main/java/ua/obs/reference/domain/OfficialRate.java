package ua.obs.reference.domain;

import java.math.BigDecimal;

public record OfficialRate(String currency, String numericCode, String name, BigDecimal uahPerUnit) {
    public static final OfficialRate HRYVNIA = new OfficialRate("UAH", "980", "Українська гривня", BigDecimal.ONE);
    public OfficialRate {
        if (currency == null || !currency.matches("[A-Z]{3}") || numericCode == null || !numericCode.matches("[0-9]{3}") || name == null
                || uahPerUnit == null || uahPerUnit.signum() <= 0 || uahPerUnit.stripTrailingZeros().scale() > 15
                || uahPerUnit.precision() - uahPerUnit.scale() > 15) throw new ReferenceProblem(ReferenceProblem.Kind.REJECTED, "INVALID_RATE");
    }
}
