package com.example.shortlink.counter;

import java.util.concurrent.atomic.AtomicLong;

/**
 * 单条短链的实时访问统计：PV 精确计数 + UV 用 HyperLogLog 估算。
 *
 * <p>注意：本实现把统计放在进程内存里，重启即丢失。生产环境应把 PV/UV 增量
 * 落到 Redis（{@code INCR} + {@code PFADD}）或定时刷到数据库。</p>
 */
public class LinkStats {

    private final AtomicLong pv = new AtomicLong(0);
    private final HyperLogLog uv = new HyperLogLog();

    public void record(String visitor) {
        pv.incrementAndGet();
        uv.add(visitor);
    }

    public long getPv() {
        return pv.get();
    }

    public long getUv() {
        return uv.estimate();
    }
}
