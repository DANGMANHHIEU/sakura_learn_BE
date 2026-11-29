package vn.sakuralearn.service;

import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.ConcurrentSkipListSet;

/** Các dịch vụ suy giảm trong một request; controller đặt header {@code X-Degraded: billing,learning}. */
public final class Degraded {
    private final Set<String> deps = new ConcurrentSkipListSet<>();

    public void add(String dependency) { deps.add(dependency); }

    public boolean isEmpty() { return deps.isEmpty(); }

    public String headerValue() { return String.join(",", new TreeSet<>(deps)); }
}
