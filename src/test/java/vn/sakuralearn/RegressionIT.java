package vn.sakuralearn;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.utility.MountableFile;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import vn.sakuralearn.service.ContentQueryService;

/**
 * Kiểm thử hồi quy HÀNH VI của monolith trên PostgreSQL thật dựng từ chính thư mục {@code ../DDL}.
 * Mỗi test tương ứng một lỗi đã gặp khi đối chiếu với backend (xem chú thích từng test).
 * {@code ddl-auto=validate} biến việc entity lệch schema thành lỗi KHỞI ĐỘNG thay vì lỗi 500 lúc chạy.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "spring.jpa.hibernate.ddl-auto=validate",
        "app.rate-limit.enabled=false",
        "spring.datasource.hikari.maximum-pool-size=30"})
@ActiveProfiles("dev")
class RegressionIT {
    static final PostgreSQLContainer<?> PG = new PostgreSQLContainer<>("postgres:16-alpine").withDatabaseName("sakuralearn");
    static {
        PG.start();
        Path ddl = Path.of("..", "DDL").toAbsolutePath().normalize();
        if (!Files.isDirectory(ddl)) throw new IllegalStateException("Không thấy thư mục DDL: " + ddl);
        for (String dir : List.of("common", "identity", "content", "learning", "billing")) {
            try (var files = Files.list(ddl.resolve(dir))) {
                for (Path f : files.filter(x -> x.toString().endsWith(".sql")).sorted().toList()) {
                    String target = "/tmp/" + dir + "_" + f.getFileName();
                    PG.copyFileToContainer(MountableFile.forHostPath(f), target);
                    try {
                        var r = PG.execInContainer("psql", "-U", PG.getUsername(), "-d", PG.getDatabaseName(), "-v", "ON_ERROR_STOP=1", "-q", "-f", target);
                        if (r.getExitCode() != 0) throw new IllegalStateException("DDL lỗi " + f + ": " + r.getStderr());
                    } catch (Exception e) { throw new IllegalStateException(e); }
                }
            } catch (java.io.IOException e) { throw new IllegalStateException(e); }
        }
    }

    @DynamicPropertySource
    static void db(DynamicPropertyRegistry r) {
        r.add("spring.datasource.url", PG::getJdbcUrl);
        r.add("spring.datasource.username", PG::getUsername);
        r.add("spring.datasource.password", PG::getPassword);
    }

    @LocalServerPort int port;
    @Autowired JdbcClient jdbc;
    @Autowired ContentQueryService content;

    static final JsonMapper JSON = JsonMapper.builder().build();
    static final HttpClient HTTP = HttpClient.newHttpClient();
    static final String WEBHOOK_SECRET = "dev-webhook-secret";   // application-dev.yml

    // ------------------------------------------------------------------ HTTP helpers
    record Resp(int status, JsonNode body) {
        String text(String field) { return body.path(field).asString(); }
    }

    Resp call(String method, String path, String token, Object body) {
        try {
            HttpRequest.Builder b = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                    .method(method, body == null ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofString(JSON.writeValueAsString(body)));
            if (body != null) b.header("Content-Type", "application/json");
            if (token != null) b.header("Authorization", "Bearer " + token);
            HttpResponse<String> r = HTTP.send(b.build(), HttpResponse.BodyHandlers.ofString());
            return new Resp(r.statusCode(), r.body() == null || r.body().isBlank() ? JSON.createObjectNode() : JSON.readTree(r.body()));
        } catch (Exception e) { throw new IllegalStateException(e); }
    }

    String register() {
        Resp r = call("POST", "/api/v1/auth/register", null,
                Map.of("email", "u" + UUID.randomUUID().toString().substring(0, 8) + "@example.com",
                        "password", "Passw0rd!x", "confirmPassword", "Passw0rd!x", "fullName", "Test"));
        assertThat(r.status()).isEqualTo(201);
        return r.text("accessToken");
    }

    String admin() {
        Resp r = call("POST", "/api/v1/auth/login", null, Map.of("email", "admin@sakura.vn", "password", "admin12345"));
        assertThat(r.status()).isEqualTo(200);
        return r.text("accessToken");
    }

    <T> List<T> parallel(int n, Callable<T> job) throws Exception {
        ExecutorService ex = Executors.newFixedThreadPool(n);
        try {
            List<Future<T>> fs = new ArrayList<>();
            for (int i = 0; i < n; i++) fs.add(ex.submit(job));
            List<T> out = new ArrayList<>();
            for (Future<T> f : fs) out.add(f.get());
            return out;
        } finally { ex.shutdown(); }
    }

    /** Tạo + xuất bản một bài free ở N5 (2 từ vựng, 1 quiz đáp án đúng = 0). */
    JsonNode publishedLesson(String adminToken, String title) {
        String skill = call("POST", "/api/v1/admin/skills", adminToken, Map.of("name", "Kỹ năng " + title)).text("id");
        Map<String, Object> body = Map.of("level", "N5", "skillId", skill, "title", title, "description", "mô tả", "durationMinutes", 20,
                "accessTier", "free", "status", "draft",
                "vocab", List.of(Map.of("kanji", "猫", "furigana", "ねこ", "meaning", "mèo"), Map.of("kanji", "犬", "furigana", "いぬ", "meaning", "chó")),
                "grammars", List.of(Map.of("pattern", "〜です", "structure", "N です", "meaning", "là")),
                "quizzes", List.of(Map.of("question", "猫?", "options", List.of("mèo", "chó", "chim", "cá"), "correctIndex", 0, "explanation", "neko")));
        Resp c = call("POST", "/api/v1/admin/lessons", adminToken, body);
        assertThat(c.status()).as("tạo bài: %s", c.body()).isEqualTo(201);
        String id = c.text("id");
        assertThat(call("PATCH", "/api/v1/admin/lessons/" + id, adminToken, Map.of("status", "published")).status()).isEqualTo(200);
        return call("GET", "/api/v1/admin/lessons/" + id, adminToken, null).body();
    }

    // ------------------------------------------------------------------ học tập
    /**
     * Lỗi gốc: entity XpEvent/QuizAttempt lệch DDL ⇒ 500; rồi "đọc entity → cộng trong Java" làm MẤT XP khi hai request
     * của cùng người dùng chạy song song; và thứ tự khóa không nhất quán làm deadlock ⇒ 503.
     */
    @Test
    void xpIsNotLostWhenSameUserWritesInParallel() throws Exception {
        String admin = admin();
        JsonNode lesson = publishedLesson(admin, "Song song " + UUID.randomUUID());
        String lessonId = lesson.path("id").asString();
        String v0 = lesson.path("vocab").get(0).path("id").asString(), v1 = lesson.path("vocab").get(1).path("id").asString();
        String q = lesson.path("quizzes").get(0).path("id").asString();

        // 6 người dùng chạy song song × 8 vòng; mỗi người gửi thẻ + bài + quiz CÙNG LÚC (giống lúc học xong một bài)
        List<String> problems = java.util.Collections.synchronizedList(new ArrayList<>());
        ExecutorService users = Executors.newFixedThreadPool(6);
        List<Future<?>> all = new ArrayList<>();
        for (int round = 0; round < 48; round++) {
            final int r0 = round;
            all.add(users.submit(() -> {
                String t = register();
                call("PUT", "/api/v1/cards/" + v0 + "/progress", t, Map.of("status", "mastered"));   // đã có dòng thống kê
                ExecutorService ex = Executors.newFixedThreadPool(3);
                List<Future<Resp>> fs = List.of(
                        ex.submit(() -> call("PUT", "/api/v1/cards/" + v1 + "/progress", t, Map.of("status", "mastered"))),
                        ex.submit(() -> call("PUT", "/api/v1/lessons/" + lessonId + "/progress", t, Map.of("completed", true))),
                        ex.submit(() -> call("POST", "/api/v1/quiz-questions/" + q + "/answers", t, Map.of("selectedIndex", 0))));
                int sum = 10;
                for (Future<Resp> f : fs) {
                    Resp r = f.get();
                    if (r.status() != 200) problems.add("vòng " + r0 + ": status " + r.status() + " " + r.body());
                    else sum += r.body().path("xpAwarded").asInt();
                }
                ex.shutdown();
                int xp = call("GET", "/api/v1/me/stats", t, null).body().path("xp").asInt();
                if (xp != sum) problems.add("vòng " + r0 + ": tổng XP " + xp + " ≠ tổng điểm đã thưởng " + sum);
                if (xp != 90) problems.add("vòng " + r0 + ": kỳ vọng 90 XP (thẻ+thẻ+bài+quiz), thực tế " + xp);
                return null;
            }));
        }
        for (Future<?> f : all) f.get();
        users.shutdown();
        assertThat(problems).as("mọi ghi song song phải thành công và không mất XP").isEmpty();
    }

    /** Idempotent: cùng nguồn chỉ thưởng một lần dù gửi đồng thời nhiều lần. */
    @Test
    void sameQuizAnswerAwardsXpOnlyOnceEvenWhenSentConcurrently() throws Exception {
        String admin = admin();
        JsonNode lesson = publishedLesson(admin, "Quiz " + UUID.randomUUID());
        String q = lesson.path("quizzes").get(0).path("id").asString();
        String t = register();
        List<Resp> rs = parallel(10, () -> call("POST", "/api/v1/quiz-questions/" + q + "/answers", t, Map.of("selectedIndex", 0)));
        assertThat(rs).allSatisfy(r -> assertThat(r.status()).isEqualTo(200));
        assertThat(rs.stream().mapToInt(r -> r.body().path("xpAwarded").asInt()).sum()).isEqualTo(20);
        assertThat(call("GET", "/api/v1/me/stats", t, null).body().path("xp").asInt()).isEqualTo(20);
    }

    /** Người dùng MỚI thao tác song song lần đầu: trước đây tranh chấp khi tạo dòng thống kê ⇒ 409/500. */
    @Test
    void firstWritesOfNewUserInParallelAllSucceed() throws Exception {
        String admin = admin();
        JsonNode lesson = publishedLesson(admin, "Lần đầu " + UUID.randomUUID());
        String v0 = lesson.path("vocab").get(0).path("id").asString(), lid = lesson.path("id").asString();
        String t = register();
        List<Resp> rs = parallel(10, () -> call("PUT", "/api/v1/cards/" + v0 + "/progress", t, Map.of("status", "mastered")));
        assertThat(rs).allSatisfy(r -> assertThat(r.status()).isEqualTo(200));
        rs = parallel(10, () -> call("PUT", "/api/v1/lessons/" + lid + "/progress", t, Map.of("completed", true)));
        assertThat(rs).allSatisfy(r -> assertThat(r.status()).isEqualTo(200));
        assertThat(call("GET", "/api/v1/me/stats", t, null).body().path("daily").path("cardsDone").asInt()).isEqualTo(10);
    }

    /** Streak phải về 0 khi bỏ lỡ ≥ 1 ngày (giờ VN), còn nguyên khi vừa học hôm qua. */
    @Test
    void streakShownAsZeroAfterMissedDay() {
        String t = register();
        UUID user = userId(t);
        jdbc.sql("INSERT INTO user_stats (user_id, current_streak, longest_streak, last_active_date) VALUES (:u, 5, 5, vn_today() - 3)").param("u", user).update();
        assertThat(call("GET", "/api/v1/me/stats", t, null).body().path("streakDays").asInt()).isZero();
        jdbc.sql("UPDATE user_stats SET last_active_date = vn_today() - 1 WHERE user_id = :u").param("u", user).update();
        assertThat(call("GET", "/api/v1/me/stats", t, null).body().path("streakDays").asInt()).isEqualTo(5);
    }

    /** Lấy user id từ claim {@code sub} của access token. */
    static UUID userId(String jwt) {
        String payload = new String(java.util.Base64.getUrlDecoder().decode(jwt.split("\\.")[1]), StandardCharsets.UTF_8);
        return UUID.fromString(JSON.readTree(payload).path("sub").asString());
    }

    // ------------------------------------------------------------------ billing
    /** Bấm "Mua" nhiều lần cùng lúc: một đơn duy nhất, không 500 (trước đây 4/8 yêu cầu lỗi). */
    @Test
    void concurrentCreateOrderReturnsTheSameOrder() throws Exception {
        String t = register();
        String plan = purchasablePlan(t);
        List<Resp> rs = parallel(8, () -> call("POST", "/api/v1/orders", t, Map.of("planId", plan)));
        assertThat(rs.stream().map(Resp::status)).allMatch(s -> s == 200 || s == 201);
        assertThat(rs.stream().filter(r -> r.status() == 201)).hasSize(1);
        assertThat(rs.stream().map(r -> r.text("id")).collect(java.util.stream.Collectors.toSet())).hasSize(1);
    }

    /** Cổng thanh toán gửi lại webhook đồng thời: tất cả 200, đúng MỘT lần kích hoạt gói (trước đây 7/8 lỗi 500). */
    @Test
    void concurrentDuplicateWebhookActivatesExactlyOnce() throws Exception {
        String t = register();
        Resp order = call("POST", "/api/v1/orders", t, Map.of("planId", purchasablePlan(t)));
        String payload = JSON.writeValueAsString(Map.of("txnId", "T" + UUID.randomUUID(), "amountVnd", order.body().path("amountVnd").asLong(),
                "content", "CK " + order.text("transferContent")));
        List<Resp> rs = parallel(8, () -> webhook(payload, WEBHOOK_SECRET));
        assertThat(rs).allSatisfy(r -> assertThat(r.status()).isEqualTo(200));
        assertThat(rs.stream().filter(r -> !r.body().path("duplicate").asBoolean())).hasSize(1);
        UUID orderId = UUID.fromString(order.text("id"));
        assertThat(jdbc.sql("SELECT count(*) FROM subscriptions WHERE order_id = :o").param("o", orderId).query(Long.class).single()).isEqualTo(1L);
        assertThat(call("GET", "/api/v1/orders/" + order.text("id"), t, null).text("status")).isEqualTo("paid");
    }

    @Test
    void webhookWithBadSignatureIsRejectedAndNothingStored() {
        String payload = "{\"txnId\":\"bad-sig-1\",\"amountVnd\":1000,\"content\":\"x\"}";
        assertThat(webhook(payload, "sai-khoa").status()).isEqualTo(401);
        assertThat(jdbc.sql("SELECT count(*) FROM payment_transactions WHERE provider_txn_id = 'bad-sig-1'").query(Long.class).single()).isZero();
    }

    /** Hai đơn của cùng người dùng thanh toán đồng thời: hai kỳ nối tiếp, không chồng lấn (ràng buộc subs_no_overlap). */
    @Test
    void twoOrdersOfSameUserPaidConcurrentlyDoNotOverlap() throws Exception {
        String t = register();
        List<String> plans = purchasablePlans(t);
        Resp a = call("POST", "/api/v1/orders", t, Map.of("planId", plans.get(0)));
        Resp b = plans.size() > 1 ? call("POST", "/api/v1/orders", t, Map.of("planId", plans.get(1))) : null;
        List<Callable<Resp>> jobs = new ArrayList<>();
        for (Resp o : b == null ? List.of(a) : List.of(a, b)) {
            String p = JSON.writeValueAsString(Map.of("txnId", "P" + UUID.randomUUID(), "amountVnd", o.body().path("amountVnd").asLong(), "content", "CK " + o.text("transferContent")));
            jobs.add(() -> webhook(p, WEBHOOK_SECRET));
        }
        ExecutorService ex = Executors.newFixedThreadPool(2);
        for (Future<Resp> f : jobs.stream().map(ex::submit).toList()) assertThat(f.get().status()).isEqualTo(200);
        ex.shutdown();
        UUID user = userId(t);
        assertThat(jdbc.sql("SELECT count(*) FROM subscriptions WHERE user_id = :u").param("u", user).query(Long.class).single()).isEqualTo(b == null ? 1L : 2L);
    }

    String purchasablePlan(String token) { return purchasablePlans(token).get(0); }

    List<String> purchasablePlans(String token) {
        JsonNode plans = call("GET", "/api/v1/plans", token, null).body();
        List<String> ids = new ArrayList<>();
        for (JsonNode p : plans) if (p.path("purchasable").asBoolean()) ids.add(p.path("id").asString());
        assertThat(ids).isNotEmpty();
        return ids;
    }

    Resp webhook(String payload, String secret) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            String sig = java.util.HexFormat.of().formatHex(mac.doFinal(payload.getBytes(StandardCharsets.UTF_8)));
            HttpResponse<String> r = HTTP.send(HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/api/v1/payments/webhook"))
                    .header("Content-Type", "application/json").header("X-Signature", sig)
                    .POST(HttpRequest.BodyPublishers.ofString(payload)).build(), HttpResponse.BodyHandlers.ofString());
            return new Resp(r.statusCode(), r.body().isBlank() ? JSON.createObjectNode() : JSON.readTree(r.body()));
        } catch (Exception e) { throw new IllegalStateException(e); }
    }

    // ------------------------------------------------------------------ admin
    /** Lỗi gốc: AuditLog.ip (String) vào cột inet ⇒ MỌI thao tác ghi của admin trả 500; get-or-create kỹ năng phải không phân biệt hoa/thường. */
    @Test
    void adminWritesAreAuditedAndSkillCreateIsIdempotent() {
        String admin = admin();
        String name = "Kỹ năng " + UUID.randomUUID();
        Resp a = call("POST", "/api/v1/admin/skills", admin, Map.of("name", name));
        Resp b = call("POST", "/api/v1/admin/skills", admin, Map.of("name", name.toUpperCase()));
        assertThat(a.status()).isEqualTo(200);
        assertThat(b.text("id")).isEqualTo(a.text("id"));
        assertThat(jdbc.sql("SELECT count(*) FROM audit_logs WHERE action = 'skill.create' AND entity_id = :e").param("e", UUID.fromString(a.text("id")))
                .query(Long.class).single()).isGreaterThanOrEqualTo(1L);
    }

    /** Lỗi gốc: JPQL ghép chuỗi sai ⇒ 500; rồi tìm kiếm không bỏ dấu và không escape '%'. */
    @Test
    void adminListFiltersIgnoreAccentsAndTreatPercentLiterally() {
        String admin = admin();
        String key = UUID.randomUUID().toString().substring(0, 8);
        publishedLesson(admin, "Bài so sánh " + key);
        Resp withAccent = call("GET", "/api/v1/admin/lessons?q=" + java.net.URLEncoder.encode("so sánh " + key, StandardCharsets.UTF_8), admin, null);
        Resp noAccent = call("GET", "/api/v1/admin/lessons?q=" + java.net.URLEncoder.encode("so sanh " + key, StandardCharsets.UTF_8), admin, null);
        assertThat(withAccent.status()).isEqualTo(200);
        assertThat(withAccent.body().path("totalElements").asInt()).isEqualTo(1);
        assertThat(noAccent.body().path("totalElements").asInt()).isEqualTo(1);
        assertThat(call("GET", "/api/v1/admin/lessons?q=%25", admin, null).body().path("totalElements").asInt()).isZero();
        assertThat(call("GET", "/api/v1/admin/lessons?level=N5&status=published&page=0&size=5", admin, null).status()).isEqualTo(200);
    }

    // ------------------------------------------------------------------ xóa mềm
    /**
     * Lỗi gốc: @SQLRestriction làm lazy-load lesson của vocab/quiz ném EntityNotFoundException ⇒ 500 (backend: 404), và
     * job đối soát mồ côi không phân loại được. Giờ: bài xóa mềm = "không tồn tại".
     */
    @Test
    void contentOfSoftDeletedLessonIsNotFoundAndReportedMissing() {
        String admin = admin();
        JsonNode lesson = publishedLesson(admin, "Sẽ xóa " + UUID.randomUUID());
        UUID lid = UUID.fromString(lesson.path("id").asString());
        UUID vocab = UUID.fromString(lesson.path("vocab").get(0).path("id").asString());
        UUID quiz = UUID.fromString(lesson.path("quizzes").get(0).path("id").asString());
        String t = register();
        assertThat(call("DELETE", "/api/v1/admin/lessons/" + lid, admin, null).status()).isEqualTo(204);

        assertThat(call("PUT", "/api/v1/cards/" + vocab + "/progress", t, Map.of("status", "mastered")).status()).isEqualTo(404);
        assertThat(call("POST", "/api/v1/quiz-questions/" + quiz + "/answers", t, Map.of("selectedIndex", 0)).status()).isEqualTo(404);
        assertThat(call("GET", "/api/v1/lessons/" + lid, t, null).status()).isEqualTo(404);
        assertThat(content.existingLessons(List.of(lid))).isEmpty();
        assertThat(content.existingVocab(List.of(vocab))).isEmpty();
        assertThat(content.existingQuiz(List.of(quiz))).isEmpty();
    }

    /** KPI "tổng flashcard" không đếm từ vựng của bài đã xóa mềm. */
    @Test
    void adminStatsExcludeSoftDeletedLessons() {
        String admin = admin();
        long before = call("GET", "/api/v1/admin/stats", admin, null).body().path("totalFlashcards").asLong();
        JsonNode lesson = publishedLesson(admin, "KPI " + UUID.randomUUID());
        assertThat(call("GET", "/api/v1/admin/stats", admin, null).body().path("totalFlashcards").asLong()).isEqualTo(before + 2);
        call("DELETE", "/api/v1/admin/lessons/" + lesson.path("id").asString(), admin, null);
        assertThat(call("GET", "/api/v1/admin/stats", admin, null).body().path("totalFlashcards").asLong()).isEqualTo(before);
    }

    // ------------------------------------------------------------------ phiên
    @Test
    void registerRequiresMatchingConfirmPassword() {
        String email = "m" + UUID.randomUUID().toString().substring(0, 8) + "@example.com";
        Resp r = call("POST", "/api/v1/auth/register", null,
                Map.of("email", email, "password", "Passw0rd!x", "confirmPassword", "Passw0rd!y", "fullName", "Mismatch"));
        assertThat(r.status()).isEqualTo(422);
        assertThat(r.text("code")).isEqualTo("VALIDATION_FAILED");
    }

    @Test
    void refreshTokenReuseRevokesWholeFamily() throws Exception {
        String email = "r" + UUID.randomUUID().toString().substring(0, 8) + "@example.com";
        call("POST", "/api/v1/auth/register", null,
                Map.of("email", email, "password", "Passw0rd!x", "confirmPassword", "Passw0rd!x", "fullName", "R"));
        HttpResponse<String> login = HTTP.send(HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/api/v1/auth/login"))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(JSON.writeValueAsString(Map.of("email", email, "password", "Passw0rd!x")))).build(), HttpResponse.BodyHandlers.ofString());
        String old = cookie(login);
        HttpResponse<String> next = refresh(old);
        assertThat(next.statusCode()).isEqualTo(200);
        String fresh = cookie(next);
        assertThat(refresh(old).statusCode()).as("dùng lại token cũ ⇒ bị từ chối").isEqualTo(401);
        assertThat(refresh(fresh).statusCode()).as("nghi bị đánh cắp ⇒ thu hồi cả họ token").isEqualTo(401);
        assertThat(jdbc.sql("SELECT count(*) FROM refresh_tokens WHERE ip IS NOT NULL").query(Long.class).single()).as("ip được ghi").isGreaterThan(0L);
    }

    static String cookie(HttpResponse<String> r) {
        return r.headers().allValues("set-cookie").stream().filter(c -> c.startsWith("refresh_token=")).map(c -> c.substring(14, c.indexOf(';'))).findFirst().orElseThrow();
    }

    HttpResponse<String> refresh(String token) throws Exception {
        return HTTP.send(HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/api/v1/auth/refresh"))
                .header("Cookie", "refresh_token=" + token).POST(HttpRequest.BodyPublishers.noBody()).build(), HttpResponse.BodyHandlers.ofString());
    }

    @Test
    void healthReadinessIsUp() {
        assertThat(call("GET", "/actuator/health/readiness", null, null).text("status")).isEqualTo("UP");
    }
}
