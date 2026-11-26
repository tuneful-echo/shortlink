package com.example.shortlink.id;

import com.example.shortlink.config.ShortLinkProperties;
import com.example.shortlink.repo.SegmentRepository;
import org.springframework.stereotype.Component;

import java.util.concurrent.atomic.AtomicLong;

/**
 * 号段模式发号器（对标美团 Leaf-segment）。
 *
 * <p>为什么不直接用数据库自增主键？</p>
 * <ul>
 *   <li>数据库自增每次插入都要访问 DB，短链是写少读多的业务，但瞬时批量导入时仍是瓶颈；</li>
 *   <li>自增 ID 不利于将来分库分表（不同库会重复）。</li>
 * </ul>
 *
 * <p>号段做法：一次从 DB 领 {@code step=1000} 个号缓存在内存里，本地 {@link AtomicLong}
 * 自增分发；用完了再领下一段。这样 DB 的 QPS 被摊薄 1000 倍，
 * 而且多个实例各领不同号段，不会冲突（代价是号段之间有空洞，短链业务完全能接受）。</p>
 *
 * <p>单机兜底：用 {@code synchronized} 保证"领号段"这一步不会并发重入。</p>
 */
@Component
public class SegmentIdGenerator {

    private static final String BIZ_TAG = "short_link";

    private final SegmentRepository segmentRepository;
    private final int step;
    private final AtomicLong current = new AtomicLong(0);
    private final AtomicLong max = new AtomicLong(0);

    public SegmentIdGenerator(SegmentRepository segmentRepository, ShortLinkProperties properties) {
        this.segmentRepository = segmentRepository;
        this.step = Math.max(1, properties.getIdStep());
    }

    public long nextId() {
        while (true) {
            long cur = current.get();
            long bound = max.get();
            if (cur < bound) {
                if (current.compareAndSet(cur, cur + 1)) {
                    return cur + 1;
                }
                continue;
            }
            // 号段用完，去 DB 领新的一段
            loadNewSegment(bound);
        }
    }

    private synchronized void loadNewSegment(long observedMax) {
        // 双重检查：可能已被其他线程领过了
        if (max.get() > observedMax) {
            return;
        }
        long newMax = segmentRepository.addAndGetMaxId(BIZ_TAG, step);
        max.set(newMax);
        current.set(newMax - step);
    }

    /** 便于测试与监控：当前号段剩余可用数量 */
    public long remaining() {
        return max.get() - current.get();
    }
}
