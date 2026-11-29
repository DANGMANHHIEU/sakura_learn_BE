package vn.sakuralearn.config;

import jakarta.persistence.EntityManagerFactory;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import org.springframework.core.env.Environment;
import org.springframework.orm.jpa.JpaTransactionManager;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.PlatformTransactionManager;
import vn.sakuralearn.service.*;

@Configuration
public class AppConfig {

    @Bean
    @Primary
    public PlatformTransactionManager transactionManager(EntityManagerFactory emf) {
        return new JpaTransactionManager(emf);
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder(10);
    }

    @Bean
    public IdentityProperties identityProperties(Environment env) {
        return IdentityProperties.of(env);
    }

    @Bean
    public BillingProperties billingProperties(Environment env) {
        return BillingProperties.of(env);
    }

    @Bean
    public PaymentGatewayAdapter paymentGatewayAdapter(BillingProperties p) {
        return new HmacGatewayAdapter(p.provider(), p.hmacSecret());
    }

    @Bean
    public TokenService tokenService(JwtKeys keys, IdentityProperties p) {
        return new TokenService(keys, p.issuer(), p.accessTtl());
    }

    @Bean
    public LoginAttemptLimiter loginAttemptLimiter(IdentityProperties p) {
        return new LoginAttemptLimiter(p.loginMaxAttempts(), p.loginWindow());
    }

    @Bean(destroyMethod = "close")
    public ExecutorService bffExecutor() {
        return Executors.newVirtualThreadPerTaskExecutor();
    }
}
