package com.example.shortlink.repo;

import com.example.shortlink.entity.Link;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

import java.util.List;

/**
 * 短链表数据访问层。
 *
 * <p>注意 code 上有唯一索引 {@code uk_code}：并发创建同一自定义短码时，
 * 数据库唯一约束是最后一道防线，业务层捕获 {@code DuplicateKeyException} 后重试。</p>
 */
@Repository
public class LinkRepository {

    private static final RowMapper<Link> ROW_MAPPER = (rs, rowNum) -> {
        Link link = new Link();
        link.setId(rs.getLong("id"));
        link.setCode(rs.getString("code"));
        link.setUrl(rs.getString("url"));
        long expire = rs.getLong("expire_at");
        link.setExpireAt(rs.wasNull() ? null : expire);
        link.setCreateTime(rs.getLong("create_time"));
        link.setStatus(rs.getInt("status"));
        return link;
    };

    private final JdbcTemplate jdbcTemplate;

    public LinkRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public int insert(Link link) {
        return jdbcTemplate.update(
                "INSERT INTO t_link (id, code, url, expire_at, create_time, status) VALUES (?, ?, ?, ?, ?, ?)",
                link.getId(), link.getCode(), link.getUrl(), link.getExpireAt(),
                link.getCreateTime(), link.getStatus());
    }

    public Link findByCode(String code) {
        List<Link> list = jdbcTemplate.query(
                "SELECT id, code, url, expire_at, create_time, status FROM t_link WHERE code = ?",
                ROW_MAPPER, code);
        return list.isEmpty() ? null : list.get(0);
    }

    public boolean existsByCode(String code) {
        Integer count = jdbcTemplate.queryForObject(
                "SELECT COUNT(1) FROM t_link WHERE code = ?", Integer.class, code);
        return count != null && count > 0;
    }

    public int deleteByCode(String code) {
        return jdbcTemplate.update("UPDATE t_link SET status = 0 WHERE code = ?", code);
    }

    public long countAll() {
        Long count = jdbcTemplate.queryForObject("SELECT COUNT(1) FROM t_link", Long.class);
        return count == null ? 0L : count;
    }

    public long countActive() {
        Long count = jdbcTemplate.queryForObject(
                "SELECT COUNT(1) FROM t_link WHERE status = 1", Long.class);
        return count == null ? 0L : count;
    }

    /**
     * 把表里所有现存短码加载出来预热布隆过滤器（重启后布隆过滤器是空的，
     * 不预热会把所有真实存在的短码判成"不存在"，属于必须处理的坑）。
     */
    public List<String> listAllCodes() {
        return jdbcTemplate.queryForList(
                "SELECT code FROM t_link WHERE status = 1", String.class);
    }
}
