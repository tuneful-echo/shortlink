package com.example.shortlink.repo;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/**
 * 号段表的数据访问层。
 *
 * <p>只做两件事：{@code max_id = max_id + step} 和读回新的 max_id。
 * 这两步放在一个同步块里（见 SegmentIdGenerator），保证单实例内不会重复发号；
 * 多实例部署时每个实例领到不同号段，天然不冲突。</p>
 */
@Repository
public class SegmentRepository {

    private final JdbcTemplate jdbcTemplate;

    public SegmentRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    /**
     * 原子地把号段推进 step，并返回推进后的 max_id。
     */
    public long addAndGetMaxId(String bizTag, int step) {
        int updated = jdbcTemplate.update(
                "UPDATE id_segment SET max_id = max_id + ?, update_time = ? WHERE biz_tag = ?",
                step, System.currentTimeMillis(), bizTag);
        if (updated == 0) {
            throw new IllegalStateException("号段未初始化: bizTag=" + bizTag);
        }
        Long maxId = jdbcTemplate.queryForObject(
                "SELECT max_id FROM id_segment WHERE biz_tag = ?", Long.class, bizTag);
        return maxId == null ? 0L : maxId;
    }
}
