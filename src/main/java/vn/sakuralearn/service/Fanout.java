package vn.sakuralearn.service;

import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;
import org.slf4j.MDC;
import org.springframework.stereotype.Component;
import vn.sakuralearn.config.ApiException;

/** Gọi song song mỗi nguồn trên executor virtual-thread, chuyển lỗi thành kết quả có kiểm soát (BE.md §2.2). */
@Component
public class Fanout {
    public sealed interface Outcome<T> {}
    public record Ok<T>(T value) implements Outcome<T> {}
    public record Failed<T>(String dependency, Throwable cause) implements Outcome<T> {}

    /** Hạn tổng cho một request BFF ≈ 2 s (ARCHITECTURE §9.4). */
    static final long TOTAL_BUDGET_MS = 2000;

    private final ExecutorService vt;

    public Fanout(ExecutorService bffExecutor) { this.vt = bffExecutor; }

    public <T> CompletableFuture<Outcome<T>> call(String dep, Supplier<T> s) {
        Map<String, String> mdc = MDC.getCopyOfContextMap();
        return CompletableFuture.supplyAsync(() -> {
                    if (mdc != null) MDC.setContextMap(mdc);
                    try { return s.get(); } finally { MDC.clear(); }
                }, vt)
                .orTimeout(TOTAL_BUDGET_MS, TimeUnit.MILLISECONDS)
                .<Outcome<T>>thenApply(Ok::new)
                .exceptionally(e -> new Failed<>(dep, e instanceof CompletionException ce && ce.getCause() != null ? ce.getCause() : e));
    }

    /** Nguồn KHÔNG suy giảm được: lỗi hạ tầng ⇒ 503; lỗi nghiệp vụ (404/403/422) đi nguyên mã. */
    public static <T> T required(Outcome<T> o, String dep) {
        if (o instanceof Ok<T> ok) return ok.value();
        Throwable c = ((Failed<T>) o).cause();
        if (c instanceof ApiException a) throw a;
        throw ApiException.dependencyUnavailable(dep);
    }

    /** Nguồn suy giảm được: lỗi hạ tầng ⇒ giá trị dự phòng + đánh dấu; lỗi nghiệp vụ vẫn ném. */
    public static <T> T optional(Outcome<T> o, String dep, T fallback, Degraded d) {
        if (o instanceof Ok<T> ok) return ok.value();
        Throwable c = ((Failed<T>) o).cause();
        if (c instanceof ApiException a && a.code() != vn.sakuralearn.config.ErrorCode.DEPENDENCY_UNAVAILABLE
                && a.code() != vn.sakuralearn.config.ErrorCode.INTERNAL_ERROR) throw a;
        d.add(dep);
        return fallback;
    }
}
