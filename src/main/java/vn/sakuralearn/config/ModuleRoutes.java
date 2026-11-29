package vn.sakuralearn.config;

/**
 * Bảng định tuyến đường dẫn → module sở hữu cho log/metric.
 */
public final class ModuleRoutes {
    private ModuleRoutes() {}

    public static String moduleOf(String path) {
        if (path == null) return "unknown";
        if (path.startsWith("/api/v1/auth/") || path.equals("/.well-known/jwks.json")) return "identity";
        if (path.startsWith("/api/v1/me/stats") || path.startsWith("/api/v1/me/settings") || path.startsWith("/api/v1/cards/")
                || path.startsWith("/api/v1/quiz-questions/") || (path.startsWith("/api/v1/lessons/") && path.endsWith("/progress"))) return "learning";
        if (path.equals("/api/v1/me") || path.startsWith("/api/v1/lessons/") || (path.startsWith("/api/v1/levels/") && (path.endsWith("/lessons") || path.endsWith("/flashcards")))) return "bff";
        if (path.equals("/api/v1/levels") || path.startsWith("/api/v1/admin/")) return "content";
        if (path.startsWith("/api/v1/plans") || path.startsWith("/api/v1/orders") || path.startsWith("/api/v1/payments/") || path.startsWith("/api/v1/dev/")) return "billing";
        if (path.startsWith("/actuator")) return "platform";
        return "monolith";
    }
}
