package com.example.shortlink.limiter;

/**
 * 取客户端 IP 的小工具：优先信任反向代理传来的 X-Forwarded-For。
 *
 * <p>注意：X-Forwarded-For 可被伪造，生产环境应只信任自己网关写入的那一段
 * （通常取 {@code X-Forwarded-For} 的第一个非内网地址，或直接用
 * {@code request.getRemoteAddr()} 配合网关白名单）。这里为演示从简。</p>
 */
public final class IpUtils {

    private IpUtils() {
    }

    public static String getClientIp(String remoteAddr, String forwardedFor) {
        if (forwardedFor != null && !forwardedFor.isEmpty()) {
            String first = forwardedFor.split(",")[0].trim();
            if (!first.isEmpty()) {
                return first;
            }
        }
        return remoteAddr == null ? "unknown" : remoteAddr;
    }
}
