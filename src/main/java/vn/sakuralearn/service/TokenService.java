package vn.sakuralearn.service;

import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.Date;
import java.util.List;
import java.util.UUID;
import vn.sakuralearn.config.JwtKeys;
import vn.sakuralearn.entity.User;

/** Phát hành JWT RS256 (access + token dịch vụ) và sinh/băm refresh token. Thời gian JWT lấy từ đồng hồ JVM (BE.md B6). */
public class TokenService {
    public static final String USER_AUDIENCE = "sakuralearn-api";
    private static final SecureRandom RANDOM = new SecureRandom();

    private final JwtKeys keys;
    private final String issuer;
    private final Duration accessTtl;

    public TokenService(JwtKeys keys, String issuer, Duration accessTtl) {
        this.keys = keys; this.issuer = issuer; this.accessTtl = accessTtl;
    }

    public String accessToken(User u) {
        return sign(u.getId().toString(), List.of(USER_AUDIENCE), accessTtl, new JWTClaimsSet.Builder().claim("role", u.role().dbValue()));
    }

    public String serviceToken(String clientId, String audience, List<String> scopes, Duration ttl) {
        return sign("service:" + clientId, List.of(audience), ttl, new JWTClaimsSet.Builder().claim("scope", String.join(" ", scopes)));
    }

    public Duration accessTtl() { return accessTtl; }

    private String sign(String subject, List<String> aud, Duration ttl, JWTClaimsSet.Builder b) {
        Instant now = Instant.now();
        JWTClaimsSet claims = b.issuer(issuer).subject(subject).audience(aud).jwtID(UUID.randomUUID().toString())
                .issueTime(Date.from(now)).expirationTime(Date.from(now.plus(ttl))).build();
        try {
            SignedJWT jwt = new SignedJWT(new JWSHeader.Builder(JWSAlgorithm.RS256).keyID(keys.keyId()).build(), claims);
            jwt.sign(keys.signer());
            return jwt.serialize();
        } catch (Exception e) {
            throw new IllegalStateException("Không ký được JWT", e);
        }
    }

    /** 256-bit ngẫu nhiên, base64url. */
    public static String newRefreshToken() {
        byte[] b = new byte[32];
        RANDOM.nextBytes(b);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(b);
    }

    public static byte[] hash(String token) {
        try { return MessageDigest.getInstance("SHA-256").digest(token.getBytes(java.nio.charset.StandardCharsets.UTF_8)); }
        catch (NoSuchAlgorithmException e) { throw new IllegalStateException(e); }
    }
}
