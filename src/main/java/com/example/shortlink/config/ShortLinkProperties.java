package com.example.shortlink.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * 短链服务的可调参数，全部通过 application.yml 的 {@code shortlink.*} 覆盖。
 */
@Component
@ConfigurationProperties(prefix = "shortlink")
public class ShortLinkProperties {

    /** 短链域名前缀，拼成返回给用户的完整短链 */
    private String domain = "http://localhost:8080";

    /** 系统自生成短码长度（Base62 下 6 位可容纳约 568 亿个） */
    private int codeLength = 6;

    /** 自定义短码最小长度 */
    private int customCodeMinLength = 4;

    /** 自定义短码最大长度 */
    private int customCodeMaxLength = 16;

    /** 号段发号器每次从数据库领取的号段大小 */
    private int idStep = 1000;

    /** 布隆过滤器预估元素数量 */
    private int bloomExpectedInsertions = 1_000_000;

    /** 布隆过滤器允许的误判率 */
    private double bloomFalsePositiveRate = 0.01;

    /** 单个 IP 每秒允许的请求数（滑窗限流） */
    private int limitQps = 100;

    /** 本地缓存最大条目数 */
    private long cacheMaxSize = 200_000L;

    /** 短码 -> 链接 的缓存过期时间（秒） */
    private long cacheTtlSeconds = 600L;

    /** 空值缓存过期时间（秒），用于挡住对不存在短码的重复查询 */
    private long nullCacheTtlSeconds = 60L;

    /** 原始链接最大长度 */
    private int maxUrlLength = 2048;

    /** 链接最长有效期（天），0 表示不限制 */
    private int maxExpireDays = 3650;

    /** 是否对自增 ID 做可逆混淆，避免短码可被顺序遍历 */
    private boolean codeObfuscation = true;

    public String getDomain() {
        return domain;
    }

    public void setDomain(String domain) {
        this.domain = domain;
    }

    public int getCodeLength() {
        return codeLength;
    }

    public void setCodeLength(int codeLength) {
        this.codeLength = codeLength;
    }

    public int getCustomCodeMinLength() {
        return customCodeMinLength;
    }

    public void setCustomCodeMinLength(int customCodeMinLength) {
        this.customCodeMinLength = customCodeMinLength;
    }

    public int getCustomCodeMaxLength() {
        return customCodeMaxLength;
    }

    public void setCustomCodeMaxLength(int customCodeMaxLength) {
        this.customCodeMaxLength = customCodeMaxLength;
    }

    public int getIdStep() {
        return idStep;
    }

    public void setIdStep(int idStep) {
        this.idStep = idStep;
    }

    public int getBloomExpectedInsertions() {
        return bloomExpectedInsertions;
    }

    public void setBloomExpectedInsertions(int bloomExpectedInsertions) {
        this.bloomExpectedInsertions = bloomExpectedInsertions;
    }

    public double getBloomFalsePositiveRate() {
        return bloomFalsePositiveRate;
    }

    public void setBloomFalsePositiveRate(double bloomFalsePositiveRate) {
        this.bloomFalsePositiveRate = bloomFalsePositiveRate;
    }

    public int getLimitQps() {
        return limitQps;
    }

    public void setLimitQps(int limitQps) {
        this.limitQps = limitQps;
    }

    public long getCacheMaxSize() {
        return cacheMaxSize;
    }

    public void setCacheMaxSize(long cacheMaxSize) {
        this.cacheMaxSize = cacheMaxSize;
    }

    public long getCacheTtlSeconds() {
        return cacheTtlSeconds;
    }

    public void setCacheTtlSeconds(long cacheTtlSeconds) {
        this.cacheTtlSeconds = cacheTtlSeconds;
    }

    public long getNullCacheTtlSeconds() {
        return nullCacheTtlSeconds;
    }

    public void setNullCacheTtlSeconds(long nullCacheTtlSeconds) {
        this.nullCacheTtlSeconds = nullCacheTtlSeconds;
    }

    public int getMaxUrlLength() {
        return maxUrlLength;
    }

    public void setMaxUrlLength(int maxUrlLength) {
        this.maxUrlLength = maxUrlLength;
    }

    public int getMaxExpireDays() {
        return maxExpireDays;
    }

    public void setMaxExpireDays(int maxExpireDays) {
        this.maxExpireDays = maxExpireDays;
    }

    public boolean isCodeObfuscation() {
        return codeObfuscation;
    }

    public void setCodeObfuscation(boolean codeObfuscation) {
        this.codeObfuscation = codeObfuscation;
    }
}
