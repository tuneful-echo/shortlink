package com.example.shortlink.entity;

/**
 * 短链记录。字段与 t_link 表一一对应。
 */
public class Link {

    /** 主键，由号段发号器生成（不使用数据库自增，便于将来分库分表） */
    private Long id;
    /** 短码 */
    private String code;
    /** 原始长链接 */
    private String url;
    /** 过期时间戳（毫秒），null 表示永久有效 */
    private Long expireAt;
    /** 创建时间戳（毫秒） */
    private Long createTime;
    /** 1 正常，0 已删除 */
    private Integer status;

    public Link() {
    }

    public static Link of(Long id, String code, String url, Long expireAt) {
        Link link = new Link();
        link.id = id;
        link.code = code;
        link.url = url;
        link.expireAt = expireAt;
        link.createTime = System.currentTimeMillis();
        link.status = 1;
        return link;
    }

    public boolean isExpired(long now) {
        return expireAt != null && expireAt > 0 && now > expireAt;
    }

    public boolean isActive() {
        return status != null && status == 1;
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getCode() {
        return code;
    }

    public void setCode(String code) {
        this.code = code;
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

    public Long getCreateTime() {
        return createTime;
    }

    public void setCreateTime(Long createTime) {
        this.createTime = createTime;
    }

    public Integer getStatus() {
        return status;
    }

    public void setStatus(Integer status) {
        this.status = status;
    }
}
