package com.example.shortlink.codec;

/**
 * Base62 编码器：把 10 进制自增 ID 压缩成短字符码。
 *
 * <p>为什么不用 Base64？Base64 含 {@code +} 和 {@code /}，放进 URL 需要额外转义，
 * 而且大小写混排容易被用户手抄错。Base62 只用 [0-9A-Za-z]，可安全出现在路径中。</p>
 *
 * <p>6 位 Base62 的容量是 62^6 ≈ 568 亿，足够本项目使用；
 * 若需要更短，可在 ID 达到阈值后切换到"打乱字母表"防止被顺序遍历。</p>
 */
public final class Base62Codec {

    private static final String ALPHABET =
            "0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz";
    private static final char[] CHARS = ALPHABET.toCharArray();
    private static final int BASE = 62;

    private Base62Codec() {
    }

    public static String encode(long value) {
        if (value < 0) {
            throw new IllegalArgumentException("value must be non-negative: " + value);
        }
        if (value == 0) {
            return String.valueOf(CHARS[0]);
        }
        StringBuilder sb = new StringBuilder(10);
        long v = value;
        while (v > 0) {
            sb.append(CHARS[(int) (v % BASE)]);
            v /= BASE;
        }
        return sb.reverse().toString();
    }

    public static long decode(String code) {
        if (code == null || code.isEmpty()) {
            throw new IllegalArgumentException("code is empty");
        }
        long value = 0L;
        for (int i = 0; i < code.length(); i++) {
            int digit = ALPHABET.indexOf(code.charAt(i));
            if (digit < 0) {
                throw new IllegalArgumentException("illegal base62 char: " + code.charAt(i));
            }
            value = value * BASE + digit;
        }
        return value;
    }

    /**
     * 把自增 ID 补齐成固定长度的短码，视觉上更整齐（例如 1 -> 00000Z）。
     */
    public static String encodeFixedLength(long value, int length) {
        String raw = encode(value);
        if (raw.length() >= length) {
            return raw;
        }
        StringBuilder sb = new StringBuilder(length);
        for (int i = raw.length(); i < length; i++) {
            sb.append(CHARS[0]);
        }
        return sb.append(raw).toString();
    }

    public static boolean isValid(String code) {
        if (code == null || code.isEmpty()) {
            return false;
        }
        for (int i = 0; i < code.length(); i++) {
            if (ALPHABET.indexOf(code.charAt(i)) < 0) {
                return false;
            }
        }
        return true;
    }
}
