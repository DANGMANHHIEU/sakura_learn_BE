package vn.sakuralearn.config;

/** Hằng số mã quyền dùng chung ('free' hoặc mã do billing cấp — BE.md §1.3). */
public final class AccessTier {
    public static final String FREE = "free";
    public static final String PRO = "pro";

    private AccessTier() {}
}
