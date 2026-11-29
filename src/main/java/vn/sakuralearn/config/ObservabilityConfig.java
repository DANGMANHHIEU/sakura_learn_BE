package vn.sakuralearn.config;

import io.micrometer.core.instrument.Meter;
import io.micrometer.core.instrument.Tag;
import io.micrometer.core.instrument.config.MeterFilter;
import java.sql.Connection;
import java.sql.Statement;
import javax.sql.DataSource;
import org.springframework.boot.health.contributor.Health;
import org.springframework.boot.health.contributor.HealthIndicator;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class ObservabilityConfig {

    @Bean
    MeterFilter moduleTagFilter() {
        return new MeterFilter() {
            @Override
            public Meter.Id map(Meter.Id id) {
                if (!id.getName().startsWith("http.server.requests") || id.getTag("module") != null) return id;
                return id.withTag(Tag.of("module", ModuleRoutes.moduleOf(id.getTag("uri"))));
            }
        };
    }

    @Bean
    HealthIndicator moduleDatabases(DataSource dataSource) {
        return () -> {
            Health.Builder b = Health.up();
            try (Connection conn = dataSource.getConnection();
                 Statement stmt = conn.createStatement()) {
                stmt.execute("SELECT 1");
                b.withDetail("database", "UP");
            } catch (Exception ex) {
                b.down().withDetail("database", "DOWN: " + ex.getClass().getSimpleName());
            }
            return b.build();
        };
    }
}
