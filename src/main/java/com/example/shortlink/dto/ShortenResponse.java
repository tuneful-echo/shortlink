package com.example.shortlink.dto;

/**
 * 创建短链的响应体。
 */
public class ShortenResponse {

    private String code;
    private String shortUrl;
    private String url;
    /** 过期时间戳（毫秒），null 表示永久 */
    private Long expireAt;

    public ShortenResponse() {
    }

    public ShortenResponse(String code, String shortUrl, String url, Long expireAt) {
        this.code = code;
        this.shortUrl = shortUrl;
        this.url = url;
        this.expireAt = expireAt;
    }

    public String getCode() {
        return code;
    }

    public void setCode(String code) {
        this.code = code;
    }

    public String getShortUrl() {
        return shortUrl;
    }

    public void setShortUrl(String shortUrl) {
        this.shortUrl = shortUrl;
    }

    public String getUrl() {
        return url;
    }

    public void setUrl(String url) {
        this.url = url;
    }

    public Long getExpireAt() {
        return expireAt;
    }

    public void setExpireAt(Long expireAt) {
        this.expireAt = expireAt;
    }
}
