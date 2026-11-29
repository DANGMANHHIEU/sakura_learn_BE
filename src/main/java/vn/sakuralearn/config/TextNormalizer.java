package vn.sakuralearn.config;

import java.text.Normalizer;

/** trim + Unicode NFC (không NFKC) + bỏ ký tự điều khiển trừ \n (BE.md §4.9). */
public final class TextNormalizer {
    private TextNormalizer() {}

    public static String normalize(String s) {
        if (s == null) return null;
        String nfc = Normalizer.normalize(s, Normalizer.Form.NFC);
        StringBuilder b = new StringBuilder(nfc.length());
        for (int i = 0; i < nfc.length(); i++) {
            char c = nfc.charAt(i);
            if (Character.isISOControl(c) && c != '\n') continue;
            b.append(c);
        }
        return b.toString().strip();
    }
}
