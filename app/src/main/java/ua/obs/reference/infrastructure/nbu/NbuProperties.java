package ua.obs.reference.infrastructure.nbu;

import java.util.stream.Stream;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("reference.nbu")
public record NbuProperties(String address, String certificate, String privateKey, String ca) {
    public NbuProperties {
        long present = Stream.of(address, certificate, privateKey, ca).filter(NbuProperties::present).count();
        if (present != 0 && present != 4) throw new IllegalArgumentException("Configure the NBU adapter address and all mTLS material together");
    }
    boolean configured() { return present(address); }
    private static boolean present(String value) { return value != null && !value.isBlank(); }
}
