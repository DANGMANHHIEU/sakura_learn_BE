package vn.sakuralearn.config;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSSigner;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.jwk.JWK;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.source.ImmutableJWKSet;
import com.nimbusds.jose.proc.JWSVerificationKeySelector;
import com.nimbusds.jose.proc.SecurityContext;
import com.nimbusds.jwt.proc.DefaultJWTProcessor;
import java.security.KeyFactory;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.NoSuchAlgorithmException;
import java.security.interfaces.RSAPrivateCrtKey;
import java.security.interfaces.RSAPrivateKey;
import java.security.interfaces.RSAPublicKey;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.RSAPublicKeySpec;
import java.security.spec.X509EncodedKeySpec;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Base64;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.env.Environment;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;

/**
 * Bộ khóa JWT RS256. Chỉ identity dùng {@link #signer()}; mọi module xác minh bằng khóa công khai nạp trực tiếp
 * (chế độ A) hoặc JWKS từ xa (chế độ tách). Xoay khóa: thêm khóa mới vào {@code retired-public-keys}/JWKS
 * TRƯỚC khi ký bằng nó; giữ khóa cũ đến khi mọi token cũ hết hạn (ARCHITECTURE §8.1).
 *
 * Cấu hình {@code app.security.jwt.*}: {@code private-key} (PKCS8 PEM), {@code public-key} (X509 PEM),
 * {@code key-id}, {@code retired-public-keys} ({@code kid=PEM;kid=PEM}), {@code jwks-uri}.
 * Dev không cấu hình gì ⇒ sinh cặp khóa tạm (token mất hiệu lực khi khởi động lại). Prod ⇒ fail-fast.
 */
public final class JwtKeys {
    private static final Logger log = LoggerFactory.getLogger(JwtKeys.class);

    private final RSAKey signingKey;          // có cả khóa riêng; null nếu không ký ở tiến trình này
    private final List<RSAKey> verifyKeys;    // chỉ phần công khai
    private final String jwksUri;             // != null ⇒ xác minh bằng JWKS từ xa

    private JwtKeys(RSAKey signingKey, List<RSAKey> verifyKeys, String jwksUri) {
        this.signingKey = signingKey; this.verifyKeys = verifyKeys; this.jwksUri = jwksUri;
    }

    public static JwtKeys from(Environment env) {
        String p = "app.security.jwt.";
        boolean prod = Arrays.asList(env.getActiveProfiles()).contains("prod");
        String jwksUri = blankToNull(env.getProperty(p + "jwks-uri"));
        String privPem = blankToNull(env.getProperty(p + "private-key"));
        String pubPem = blankToNull(env.getProperty(p + "public-key"));
        String kid = env.getProperty(p + "key-id", "k1");
        List<RSAKey> verify = new ArrayList<>();
        RSAKey signing = null;
        try {
            if (privPem != null) {
                RSAPrivateCrtKey priv = (RSAPrivateCrtKey) KeyFactory.getInstance("RSA")
                        .generatePrivate(new PKCS8EncodedKeySpec(decodePem(privPem)));
                RSAPublicKey pub = (RSAPublicKey) KeyFactory.getInstance("RSA")
                        .generatePublic(new RSAPublicKeySpec(priv.getModulus(), priv.getPublicExponent()));
                signing = new RSAKey.Builder(pub).privateKey(priv).keyID(kid).algorithm(JWSAlgorithm.RS256).build();
                verify.add(signing.toPublicJWK());
            } else if (pubPem != null) {
                verify.add(new RSAKey.Builder(publicKey(pubPem)).keyID(kid).algorithm(JWSAlgorithm.RS256).build());
            } else if (jwksUri == null) {
                if (prod) throw new IllegalStateException("Thiếu app.security.jwt.private-key/public-key/jwks-uri (profile prod — fail-fast)");
                KeyPairGenerator g = KeyPairGenerator.getInstance("RSA");
                g.initialize(2048);
                KeyPair kp = g.generateKeyPair();
                signing = new RSAKey.Builder((RSAPublicKey) kp.getPublic()).privateKey((RSAPrivateKey) kp.getPrivate())
                        .keyID(kid).algorithm(JWSAlgorithm.RS256).build();
                verify.add(signing.toPublicJWK());
                log.warn("JWT: dùng cặp khóa TẠM (dev). Token sẽ mất hiệu lực khi khởi động lại.");
            }
            String retired = blankToNull(env.getProperty(p + "retired-public-keys"));
            if (retired != null) {
                for (String entry : retired.split(";")) {
                    int i = entry.indexOf('=');
                    if (i <= 0) continue;
                    verify.add(new RSAKey.Builder(publicKey(entry.substring(i + 1).trim()))
                            .keyID(entry.substring(0, i).trim()).algorithm(JWSAlgorithm.RS256).build());
                }
            }
        } catch (NoSuchAlgorithmException | java.security.spec.InvalidKeySpecException e) {
            throw new IllegalStateException("Khóa JWT không hợp lệ", e);
        }
        return new JwtKeys(signing, List.copyOf(verify), jwksUri);
    }

    /** Dùng cho test: sinh khóa mới. */
    public static JwtKeys generate(String kid) {
        try {
            KeyPairGenerator g = KeyPairGenerator.getInstance("RSA");
            g.initialize(2048);
            KeyPair kp = g.generateKeyPair();
            RSAKey k = new RSAKey.Builder((RSAPublicKey) kp.getPublic()).privateKey((RSAPrivateKey) kp.getPrivate())
                    .keyID(kid).algorithm(JWSAlgorithm.RS256).build();
            return new JwtKeys(k, List.of(k.toPublicJWK()), null);
        } catch (NoSuchAlgorithmException e) { throw new IllegalStateException(e); }
    }

    public boolean canSign() { return signingKey != null; }

    public String keyId() { return requireSigning().getKeyID(); }

    public JWSSigner signer() {
        try { return new RSASSASigner(requireSigning()); }
        catch (JOSEException e) { throw new IllegalStateException(e); }
    }

    /** JWKS công khai (chỉ khóa công khai) cho {@code /.well-known/jwks.json}. */
    public JWKSet publicJwkSet() {
        List<JWK> keys = new ArrayList<>(verifyKeys);
        return new JWKSet(keys);
    }

    /** Bộ giải mã dùng chung khóa; validator do người gọi gắn. */
    public NimbusJwtDecoder decoder() {
        if (jwksUri != null) return NimbusJwtDecoder.withJwkSetUri(jwksUri).jwsAlgorithm(
                org.springframework.security.oauth2.jose.jws.SignatureAlgorithm.RS256).build();
        if (verifyKeys.isEmpty()) throw new IllegalStateException("Không có khóa công khai để xác minh JWT");
        DefaultJWTProcessor<SecurityContext> proc = new DefaultJWTProcessor<>();
        proc.setJWSKeySelector(new JWSVerificationKeySelector<>(JWSAlgorithm.RS256,
                new ImmutableJWKSet<>(new JWKSet(new ArrayList<JWK>(verifyKeys)))));
        proc.setJWTClaimsSetVerifier((claims, ctx) -> { }); // exp/iss/aud do Spring validator kiểm
        return new NimbusJwtDecoder(proc);
    }

    private RSAKey requireSigning() {
        if (signingKey == null) throw new IllegalStateException("Tiến trình này không giữ khóa ký JWT (app.security.jwt.private-key)");
        return signingKey;
    }

    private static RSAPublicKey publicKey(String pem) throws NoSuchAlgorithmException, java.security.spec.InvalidKeySpecException {
        return (RSAPublicKey) KeyFactory.getInstance("RSA").generatePublic(new X509EncodedKeySpec(decodePem(pem)));
    }

    private static byte[] decodePem(String pem) {
        String b64 = pem.replaceAll("-----(BEGIN|END)[A-Z ]+-----", "").replaceAll("\\s", "");
        return Base64.getDecoder().decode(b64);
    }

    private static String blankToNull(String s) { return s == null || s.isBlank() ? null : s; }

}
