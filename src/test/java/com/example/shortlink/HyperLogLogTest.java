package com.example.shortlink;

import com.example.shortlink.counter.HyperLogLog;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * HyperLogLog：估算误差应在标准差附近（m=16384 时理论误差约 0.81%）。
 */
class HyperLogLogTest {

    @Test
    void estimateSmallCardinality() {
        HyperLogLog hll = new HyperLogLog();
        int n = 10_000;
        for (int i = 0; i < n; i++) {
            hll.add("user-" + i);
        }
        long estimate = hll.estimate();
        double error = Math.abs(estimate - n) / (double) n;
        // 小基数走线性计数修正，误差应很小
        assertTrue(error < 0.05, "error too large: " + error + ", estimate=" + estimate);
    }

    @Test
    void estimateLargeCardinality() {
        HyperLogLog hll = new HyperLogLog();
        int n = 200_000;
        for (int i = 0; i < n; i++) {
            hll.add("visitor-" + i);
        }
        long estimate = hll.estimate();
        double error = Math.abs(estimate - n) / (double) n;
        assertTrue(error < 0.05, "error too large: " + error + ", estimate=" + estimate);
    }

    @Test
    void duplicateValuesDoNotInflateEstimate() {
        HyperLogLog hll = new HyperLogLog();
        for (int round = 0; round < 1000; round++) {
            hll.add("same-user");
        }
        long estimate = hll.estimate();
        // 1 个唯一值，估算结果应接近 1（允许 0~2 的偏差）
        assertTrue(estimate <= 2, "duplicates inflated estimate to " + estimate);
    }

    @Test
    void emptyHllReturnsZero() {
        assertEquals(0, new HyperLogLog().estimate());
    }
}
