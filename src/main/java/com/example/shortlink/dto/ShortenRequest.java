package com.example.shortlink.dto;

/**
 * 创建短链的请求体。
 */
public class ShortenRequest {

    /** 原始长链接，必填 */
    private String url;
    /** 自定义短码，可选；不填则由号段发号器生成 */
    private String code;
    /** 有效期（天），可选；不填或 0 表示永久 */
    private Integer expireDays;

    public String getUrl() {
        return url;
    }

    public void setUrl(String url) {
        this.url = url;
    }

    public String getCode() {
        return code;
    }

    public void setCode(String code) {
        this.code = code;
    }

    public Integer getExpireDays() {
        return expireDays;
    }

    public void setExpireDays(Integer expireDays) {
        this.expireDays = expireDays;
    }
}
