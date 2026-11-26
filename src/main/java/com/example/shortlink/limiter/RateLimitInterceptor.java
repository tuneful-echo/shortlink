package com.example.shortlink.limiter;

import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;

/**
 * 把 {@link SlidingWindowLimiter} 挂到 HTTP 链路上的拦截器，按客户端 IP 限流。
 */
@Component
public class RateLimitInterceptor implements HandlerInterceptor {

    private static final String HEADER_FORWARDED = "X-Forwarded-For";
    /** Servlet API 的 HttpServletResponse 没有 429 常量，这里直接写状态码 */
    private static final int TOO_MANY_REQUESTS = 429;

    private final SlidingWindowLimiter limiter;

    public RateLimitInterceptor(SlidingWindowLimiter limiter) {
        this.limiter = limiter;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler)
            throws IOException {
        String ip = IpUtils.getClientIp(request.getRemoteAddr(), request.getHeader(HEADER_FORWARDED));
        if (limiter.tryAcquire(ip)) {
            return true;
        }
        response.setStatus(TOO_MANY_REQUESTS);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.setContentType("application/json;charset=UTF-8");
        response.getWriter().write("{\"code\":42900,\"msg\":\"请求过于频繁，请稍后再试\",\"data\":null}");
        return false;
    }
}
