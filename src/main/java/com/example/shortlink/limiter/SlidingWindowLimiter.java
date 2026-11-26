package com.example.shortlink.limiter;

import com.example.shortlink.config.ShortLinkProperties;
import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import org.springframework.stereotype.Component;

import java.util.concurrent.TimeUnit;

/**
 * 滑动窗口限流器（按 IP / 任意 key）。
 *
 * <p>为什么不用固定窗口？固定窗口在窗口边界会被"打爆"：前 1 秒末尾发 100 次、
 * 后 1 秒开头再发 100 次，边界处 2 秒内实际放过了 200 次。滑动窗口把这个漏洞补掉。</p>
 *
 * <p>实现思路：把 1 秒切成 10 个 100ms 的小格，每个 key 维护一组环形计数器；
 * 每次请求把"当前小格 + 前面 9 个小格"的计数加起来，超过阈值就拒绝。
 * 单机版用 {@code synchronized} 保证一致性；分布式版可换成 Redis ZSET + Lua
 * （成员为请求时间戳，{@code ZREMRANGEBYSCORE} 清旧 + {@code ZCARD} 计数）。</p>
 */
@Component
public class SlidingWindowLimiter {

    private static final int SLOT_COUNT = 10;

    private final int limitPerWindow;
    private final long windowMillis = 1000L;
    private final long slotMillis = windowMillis / SLOT_COUNT;

    /** 用 Caffeine 存放每个 key 的窗口，10 分钟无访问自动回收，避免内存无限增长 */
    private final Cache<String, Window> windows = Caffeine.newBuilder()
            .maximumSize(200_000)
            .expireAfterAccess(10, TimeUnit.MINUTES)
            .build();

    public SlidingWindowLimiter(ShortLinkProperties properties) {
        this.limitPerWindow = Math.max(1, properties.getLimitQps());
    }

    /**
     * @return true 表示放行，false 表示已被限流
     */
    public boolean tryAcquire(String key) {
        Window window = windows.get(key, k -> new Window(SLOT_COUNT));
        return window.tryAcquire(limitPerWindow, slotMillis, SLOT_COUNT);
    }

    public int getLimitPerWindow() {
        return limitPerWindow;
    }

    static final class Window {

        private final long[] counts;
        private final long[] slotEpoch;

        Window(int slotCount) {
            this.counts = new long[slotCount];
            this.slotEpoch = new long[slotCount];
            // 初始化为 -1，保证第一次请求时所有格都会被视为过期并清零
            for (int i = 0; i < slotCount; i++) {
                this.slotEpoch[i] = -1L;
            }
        }

        synchronized boolean tryAcquire(int limit, long slotMillis, int slotCount) {
            long now = System.currentTimeMillis();
            long epoch = now / slotMillis;
            int index = (int) (epoch % slotCount);

            if (slotEpoch[index] != epoch) {
                slotEpoch[index] = epoch;
                counts[index] = 0L;
            }

            long sum = 0L;
            for (int i = 0; i < slotCount; i++) {
                // 只统计落在当前窗口内的格子
                if (epoch - slotEpoch[i] < slotCount) {
                    sum += counts[i];
                }
            }
            if (sum >= limit) {
                return false;
            }
            counts[index]++;
            return true;
        }
    }
}
