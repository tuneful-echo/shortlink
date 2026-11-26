package com.example.shortlink.service;

import com.example.shortlink.bloom.BloomFilter;
import com.example.shortlink.codec.Base62Codec;
import com.example.shortlink.codec.CodeScrambler;
import com.example.shortlink.common.ApiException;
import com.example.shortlink.config.ShortLinkProperties;
import com.example.shortlink.counter.LinkStats;
import com.example.shortlink.dto.LinkInfo;
import com.example.shortlink.dto.ShortenRequest;
import com.example.shortlink.dto.ShortenResponse;
import com.example.shortlink.dto.StatsResponse;
import com.example.shortlink.entity.Link;
import com.example.shortlink.id.SegmentIdGenerator;
import com.example.shortlink.repo.LinkRepository;
import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;

import java.net.URI;
import java.net.URISyntaxException;
import java.time.Duration;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 短链核心业务。
 *
 * <p>读路径（{@link #resolve}）：本地缓存 -> 空值缓存 -> 布隆过滤器 -> DB -> 回填缓存。
 * 这是典型的 Cache-Aside，加上布隆过滤器和空值缓存两道挡板来解决"缓存穿透"。</p>
 *
 * <p>写路径（{@link #shorten}）：号段发号 -> Base62 -> 落库（唯一索引兜底）-> 写布隆过滤器 -> 写缓存。</p>
 */
@Service
public class ShortLinkService {

    private static final Logger log = LoggerFactory.getLogger(ShortLinkService.class);

    /** 系统保留短码，避免和 API 路径冲突 */
    private static final Set<String> RESERVED_CODES = new HashSet<>(Arrays.asList(
            "api", "health", "admin", "error", "favicon.ico", "robots.txt", "static", "doc"));

    private static final int MAX_GENERATE_RETRY = 3;

    private final LinkRepository linkRepository;
    private final SegmentIdGenerator idGenerator;
    private final ShortLinkProperties properties;
    private final BloomFilter bloomFilter;
    private final CodeScrambler codeScrambler;

    /** 短码 -> 链接 的正面缓存 */
    private final Cache<String, Link> linkCache;
    /** 不存在的短码缓存，TTL 更短，防止穿透 */
    private final Cache<String, Boolean> nullCache;
    /** 访问统计，进程内 */
    private final ConcurrentHashMap<String, LinkStats> statsMap = new ConcurrentHashMap<>();

    public ShortLinkService(LinkRepository linkRepository,
                            SegmentIdGenerator idGenerator,
                            ShortLinkProperties properties,
                            BloomFilter bloomFilter,
                            CodeScrambler codeScrambler) {
        this.linkRepository = linkRepository;
        this.idGenerator = idGenerator;
        this.properties = properties;
        this.bloomFilter = bloomFilter;
        this.codeScrambler = codeScrambler;
        this.linkCache = Caffeine.newBuilder()
                .maximumSize(properties.getCacheMaxSize())
                .expireAfterWrite(Duration.ofSeconds(properties.getCacheTtlSeconds()))
                .build();
        this.nullCache = Caffeine.newBuilder()
                .maximumSize(properties.getCacheMaxSize())
                .expireAfterWrite(Duration.ofSeconds(properties.getNullCacheTtlSeconds()))
                .build();
    }

    /**
     * 重启后布隆过滤器是空的。如果不预热，所有真实存在的短码都会被判成"一定不存在"，
     * 直接 404 —— 这是布隆过滤器最经典的坑，必须在启动时把存量短码灌进去。
     */
    @EventListener(ApplicationReadyEvent.class)
    public void warmUpBloomFilter() {
        List<String> codes = linkRepository.listAllCodes();
        for (String code : codes) {
            bloomFilter.add(code);
        }
        log.info("布隆过滤器预热完成，载入短码 {} 个，位图 {} bit，哈希 {} 次",
                codes.size(), bloomFilter.getBitSize(), bloomFilter.getHashCount());
    }

    // ------------------------------------------------------------------ 写

    public ShortenResponse shorten(ShortenRequest request) {
        if (request == null) {
            throw ApiException.badRequest("请求体不能为空");
        }
        String url = normalizeUrl(request.getUrl());
        String customCode = trimToNull(request.getCode());
        Long expireAt = resolveExpireAt(request.getExpireDays());

        if (customCode != null) {
            validateCustomCode(customCode);
            if (linkRepository.existsByCode(customCode)) {
                throw ApiException.conflict("短码 " + customCode + " 已被占用");
            }
        }

        for (int attempt = 0; attempt < MAX_GENERATE_RETRY; attempt++) {
            long id = idGenerator.nextId();
            String code = customCode != null ? customCode : generateCode(id);
            Link link = Link.of(id, code, url, expireAt);
            try {
                linkRepository.insert(link);
            } catch (DuplicateKeyException e) {
                if (customCode != null) {
                    throw ApiException.conflict("短码 " + customCode + " 已被占用");
                }
                // 系统生成的短码撞了（概率极低），换号重试
                log.warn("short code collision, retry. code={}, attempt={}", code, attempt);
                continue;
            }
            bloomFilter.add(code);
            nullCache.invalidate(code);
            linkCache.put(code, link);
            return new ShortenResponse(code, buildShortUrl(code), url, expireAt);
        }
        throw new ApiException(50000, 500, "生成短码失败，请稍后重试");
    }

    // ------------------------------------------------------------------ 读

    /**
     * 解析短码拿到原始链接。命中不到时抛 404。
     *
     * @param visitor 访问者标识（这里用 IP），用于 UV 统计
     */
    public String resolve(String code, String visitor) {
        if (code == null || code.isEmpty() || !Base62Codec.isValid(code)) {
            throw ApiException.notFound("短链不存在");
        }
        long now = System.currentTimeMillis();

        Link link = linkCache.getIfPresent(code);
        if (link == null) {
            // 第一道挡板：空值缓存，挡住短时间内对同一个不存在短码的重复请求
            if (Boolean.TRUE.equals(nullCache.getIfPresent(code))) {
                throw ApiException.notFound("短链不存在");
            }
            // 第二道挡板：布隆过滤器。判 false 则一定不存在，连 DB 都不用查
            if (!bloomFilter.mightContain(code)) {
                nullCache.put(code, Boolean.TRUE);
                throw ApiException.notFound("短链不存在");
            }
            link = linkRepository.findByCode(code);
            if (link == null) {
                nullCache.put(code, Boolean.TRUE);
                throw ApiException.notFound("短链不存在");
            }
            if (!link.isActive() || link.isExpired(now)) {
                nullCache.put(code, Boolean.TRUE);
                throw ApiException.notFound("短链已失效");
            }
            linkCache.put(code, link);
        }

        if (link.isExpired(now) || !link.isActive()) {
            linkCache.invalidate(code);
            throw ApiException.notFound("短链已失效");
        }

        recordVisit(code, visitor);
        return link.getUrl();
    }

    public LinkInfo info(String code) {
        Link link = linkRepository.findByCode(code);
        if (link == null) {
            throw ApiException.notFound("短链不存在");
        }
        LinkInfo info = new LinkInfo();
        info.setCode(link.getCode());
        info.setShortUrl(buildShortUrl(link.getCode()));
        info.setUrl(link.getUrl());
        info.setCreateTime(link.getCreateTime());
        info.setExpireAt(link.getExpireAt());
        info.setStatus(link.getStatus());
        return info;
    }

    public StatsResponse stats(String code) {
        if (linkRepository.findByCode(code) == null) {
            throw ApiException.notFound("短链不存在");
        }
        LinkStats stats = statsMap.get(code);
        if (stats == null) {
            return new StatsResponse(code, 0L, 0L);
        }
        return new StatsResponse(code, stats.getPv(), stats.getUv());
    }

    public void delete(String code) {
        int affected = linkRepository.deleteByCode(code);
        if (affected == 0) {
            throw ApiException.notFound("短链不存在");
        }
        linkCache.invalidate(code);
        nullCache.invalidate(code);
        statsMap.remove(code);
    }

    // ------------------------------------------------------------------ 辅助

    /**
     * 自增 ID -> 短码。先做可逆混淆把连续 ID 打散，再 Base62 定长编码。
     */
    private String generateCode(long id) {
        if (id >= codeScrambler.capacity()) {
            throw new IllegalStateException("号段已用尽，请扩容 code-length");
        }
        long value = properties.isCodeObfuscation() ? codeScrambler.scramble(id) : id;
        return Base62Codec.encodeFixedLength(value, properties.getCodeLength());
    }

    private void recordVisit(String code, String visitor) {
        LinkStats stats = statsMap.computeIfAbsent(code, k -> new LinkStats());
        stats.record(visitor == null ? "unknown" : visitor);
    }

    private String buildShortUrl(String code) {
        String domain = properties.getDomain();
        if (domain.endsWith("/")) {
            domain = domain.substring(0, domain.length() - 1);
        }
        return domain + "/" + code;
    }

    private String normalizeUrl(String raw) {
        String url = trimToNull(raw);
        if (url == null) {
            throw ApiException.badRequest("url 不能为空");
        }
        if (url.length() > properties.getMaxUrlLength()) {
            throw ApiException.badRequest("url 长度不能超过 " + properties.getMaxUrlLength());
        }
        try {
            URI uri = new URI(url);
            String scheme = uri.getScheme();
            if (scheme == null
                    || !("http".equalsIgnoreCase(scheme) || "https".equalsIgnoreCase(scheme))) {
                throw ApiException.badRequest("只支持 http / https 链接");
            }
            if (uri.getHost() == null || uri.getHost().isEmpty()) {
                throw ApiException.badRequest("url 缺少主机名");
            }
        } catch (URISyntaxException e) {
            throw ApiException.badRequest("url 格式不正确：" + e.getMessage());
        }
        return url;
    }

    private void validateCustomCode(String code) {
        if (code.length() < properties.getCustomCodeMinLength()
                || code.length() > properties.getCustomCodeMaxLength()) {
            throw ApiException.badRequest("自定义短码长度需在 "
                    + properties.getCustomCodeMinLength() + " ~ "
                    + properties.getCustomCodeMaxLength() + " 之间");
        }
        if (!Base62Codec.isValid(code)) {
            throw ApiException.badRequest("自定义短码只能包含数字和大小写字母");
        }
        if (RESERVED_CODES.contains(code.toLowerCase())) {
            throw ApiException.badRequest("该短码为系统保留字");
        }
    }

    private Long resolveExpireAt(Integer expireDays) {
        if (expireDays == null || expireDays <= 0) {
            return null;
        }
        int maxDays = properties.getMaxExpireDays();
        if (maxDays > 0 && expireDays > maxDays) {
            throw ApiException.badRequest("有效期不能超过 " + maxDays + " 天");
        }
        return System.currentTimeMillis() + Duration.ofDays(expireDays).toMillis();
    }

    private static String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    // ------------------------------------------------------------------ 供健康检查使用

    public long totalLinks() {
        return linkRepository.countAll();
    }

    public long bloomBits() {
        return bloomFilter.countSetBits();
    }

    public long cachedLinks() {
        return linkCache.estimatedSize();
    }

    public long cachedNulls() {
        return nullCache.estimatedSize();
    }
}
