package ua.obs.reference;

import java.time.Clock;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;
import org.springframework.context.annotation.Bean;
import org.springframework.scheduling.annotation.EnableScheduling;
import ua.obs.tls.HybridTls;

@SpringBootApplication
@ConfigurationPropertiesScan
@EnableScheduling
public class ReferenceDataApplication {
    public static void main(String[] args) {
        HybridTls.require();
        SpringApplication.run(ReferenceDataApplication.class, args);
    }

    @Bean Clock clock() { return Clock.systemUTC(); }
}
