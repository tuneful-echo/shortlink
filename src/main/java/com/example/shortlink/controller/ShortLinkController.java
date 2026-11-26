package com.example.shortlink.controller;

import com.example.shortlink.common.Result;
import com.example.shortlink.common.UrlUtils;
import com.example.shortlink.config.ShortLinkProperties;
import com.example.shortlink.dto.LinkInfo;
import com.example.shortlink.dto.ShortenRequest;
import com.example.shortlink.dto.ShortenResponse;
import com.example.shortlink.dto.StatsResponse;
import com.example.shortlink.limiter.IpUtils;
import com.example.shortlink.limiter.SlidingWindowLimiter;
import com.example.shortlink.service.ShortLinkService;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import javax.servlet.http.HttpServletRequest;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 短链服务对外接口。
 *
 * <p>HTTP 语义：</p>
 * <ul>
 *   <li>201/200 创建成功（这里统一 200 + 业务码 0）</li>
 *   <li>302 Found 跳转：选 302 而不是 301，因为 301 会被浏览器和搜索引擎长期缓存，
 *       之后统计不到访问量，也无法在链接失效后及时收回</li>
 *   <li>404 短码不存在或已失效</li>
 *   <li>429 触发限流</li>
 * </ul>
 */
@RestController
public class ShortLinkController {

    private final ShortLinkService service;
    private final ShortLinkProperties properties;
    private final SlidingWindowLimiter limiter;

    public ShortLinkController(ShortLinkService service,
                               ShortLinkProperties properties,
                               SlidingWindowLimiter limiter) {
        this.service = service;
        this.properties = properties;
        this.limiter = limiter;
    }

    @PostMapping("/api/shorten")
    public Result<ShortenResponse> shorten(@RequestBody ShortenRequest request) {
        return Result.ok(service.shorten(request));
    }

    @GetMapping("/api/info/{code}")
    public Result<LinkInfo> info(@PathVariable String code) {
        return Result.ok(service.info(code));
    }

    @GetMapping("/api/stats/{code}")
    public Result<StatsResponse> stats(@PathVariable String code) {
        return Result.ok(service.stats(code));
    }

    @DeleteMapping("/api/link/{code}")
    public Result<Void> delete(@PathVariable String code) {
        service.delete(code);
        return Result.ok(null);
    }

    /**
     * 短链跳转。默认 302，加 {@code ?permanent=true} 返回 301。
     */
    @GetMapping("/{code}")
    public ResponseEntity<Void> redirect(@PathVariable String code,
                                         @RequestParam(value = "permanent", defaultValue = "false") boolean permanent,
                                         HttpServletRequest request) {
        String visitor = IpUtils.getClientIp(request.getRemoteAddr(),
                request.getHeader("X-Forwarded-For"));
        String target = service.resolve(code, visitor);

        HttpHeaders headers = new HttpHeaders();
        headers.setLocation(UrlUtils.toSafeUri(target));
        // 302 跳转不要被缓存，否则后续访问统计不到
        headers.setCacheControl("no-store, no-cache, must-revalidate");
        HttpStatus status = permanent ? HttpStatus.MOVED_PERMANENTLY : HttpStatus.FOUND;
        return new ResponseEntity<>(headers, status);
    }

    @GetMapping("/api/health")
    public Result<Map<String, Object>> health() {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("status", "UP");
        data.put("totalLinks", service.totalLinks());
        data.put("cachedLinks", service.cachedLinks());
        data.put("cachedNulls", service.cachedNulls());
        data.put("bloomSetBits", service.bloomBits());
        data.put("limitQpsPerIp", limiter.getLimitPerWindow());
        data.put("codeLength", properties.getCodeLength());
        return Result.ok(data);
    }
}
