package vn.sakuralearn.controller;

import java.util.Map;
import java.util.concurrent.TimeUnit;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import vn.sakuralearn.config.JwtKeys;

/** Khóa công khai (có {@code kid}) cho chế độ tách và cho bên thứ ba; công khai, không qua /api/v1. */
@RestController
class JwksController {
    private final JwtKeys keys;

    JwksController(JwtKeys keys) { this.keys = keys; }

    @GetMapping("/.well-known/jwks.json")
    ResponseEntity<Map<String, Object>> jwks() {
        return ResponseEntity.ok().cacheControl(CacheControl.maxAge(5, TimeUnit.MINUTES).cachePublic())
                .body(keys.publicJwkSet().toJSONObject(true));   // true = chỉ phần công khai
    }
}
