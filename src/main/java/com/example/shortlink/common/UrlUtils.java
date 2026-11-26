package com.example.shortlink.common;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.Locale;

/**
 * URL 工具：把可能含中文/空格的链接安全地转成可放进 Location 响应头的 URI。
 */
public final class UrlUtils {

    private UrlUtils() {
    }

    public static URI toSafeUri(String url) {
        try {
            return new URI(url);
        } catch (URISyntaxException e) {
            try {
                return new URI(percentEncodeNonAscii(url));
            } catch (URISyntaxException ex) {
                throw new IllegalArgumentException("无法转换成合法 URI: " + url, ex);
            }
        }
    }

    /**
     * 只对非 ASCII 字符和空格做百分号编码，保留 :// ? & = 等结构字符。
     */
    static String percentEncodeNonAscii(String url) {
        StringBuilder sb = new StringBuilder(url.length() * 2);
        for (int i = 0; i < url.length(); ) {
            int codePoint = url.codePointAt(i);
            if (codePoint < 128 && codePoint != ' ') {
                sb.append((char) codePoint);
            } else {
                String chars = new String(Character.toChars(codePoint));
                for (byte b : chars.getBytes(java.nio.charset.StandardCharsets.UTF_8)) {
                    sb.append('%').append(String.format(Locale.ROOT, "%02X", b & 0xFF));
                }
            }
            i += Character.charCount(codePoint);
        }
        return sb.toString();
    }
}
