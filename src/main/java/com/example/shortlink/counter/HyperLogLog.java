package com.example.shortlink.counter;

import com.example.shortlink.common.HashUtils;

import java.util.concurrent.atomic.AtomicIntegerArray;

/**
 * HyperLogLog 手写实现，用于在 O(1) 空间内估算独立访客数（UV）。
 *
 * <p>原理（面试必问，简单版）：</p>
 * <ol>
 *   <li>把 64 位哈希值的高 {@code p=14} 位当作桶下标，共 {@code m=16384} 个桶；</li>
 *   <li>剩下的比特里，记录"第一个 1 出现的位置"（前导零个数 + 1），存进该桶；</li>
 *   <li>每个桶只保留历史最大值；</li>
 *   <li>用调和平均 {@code E = alpha * m^2 / sum(1/2^register)} 估算基数，
 *       并做小范围/大范围修正。</li>
 * </ol>
 *
 * <p>空间：16384 个寄存器（字节数组）≈ 16 KB，可估算上亿量级 UV，
 * 标准误差约 {@code 1.04 / sqrt(m)} ≈ 0.81%。对比 Redis 的 HyperLogLog 最多 12 KB。</p>
 */
public class HyperLogLog {

    private static final int P = 14;
    private static final int M = 1 << P;
    /** 剩余可观察位数：64 - 14 = 50 */
    private static final int REMAINING_BITS = 64 - P;

    private final AtomicIntegerArray registers = new AtomicIntegerArray(M);

    public void add(String value) {
        long hash = HashUtils.fnv1a64(value, 0x27d4eb2f165667c5L);
        int bucket = (int) (hash >>> REMAINING_BITS);
        // 把高 14 位清零，剩下的 50 位用于计算前导零
        long remaining = hash << P;
        int rank;
        if (remaining == 0L) {
            rank = REMAINING_BITS + 1;
        } else {
            rank = Long.numberOfLeadingZeros(remaining) + 1;
        }
        if (rank > REMAINING_BITS) {
            rank = REMAINING_BITS;
        }
        // CAS 更新为最大值，保证并发安全
        while (true) {
            int old = registers.get(bucket);
            if (old >= rank) {
                return;
            }
            if (registers.compareAndSet(bucket, old, rank)) {
                return;
            }
        }
    }

    /**
     * @return 估算出的基数（独立元素个数）
     */
    public long estimate() {
        double sum = 0.0;
        int zeroBuckets = 0;
        for (int i = 0; i < M; i++) {
            int r = registers.get(i);
            if (r == 0) {
                zeroBuckets++;
            }
            sum += 1.0 / (1L << r);
        }
        double alpha = 0.7213 / (1.0 + 1.079 / M);
        double estimate = alpha * M * M / sum;
        long rounded = Math.round(estimate);

        // 小范围修正（线性计数），否则元素很少时会严重高估
        if (rounded <= 2.5 * M && zeroBuckets > 0) {
            rounded = Math.round(M * Math.log((double) M / zeroBuckets));
        }
        return rounded;
    }

    public int bucketCount() {
        return M;
    }
}
