package com.example.shortlink;

import com.example.shortlink.bloom.BloomFilter;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 布隆过滤器：已插入的一定"可能存在"，未插入的误判率接近配置值。
 */
class BloomFilterTest {

    @Test
    void insertedElementsAlwaysReportedPresent() {
        BloomFilter filter = new BloomFilter(10_000, 0.01);
        for (int i = 0; i < 10_000; i++) {
            filter.add("code-" + i);
        }
        // 不能有假阴性，这是布隆过滤器能用来挡穿透的前提
        for (int i = 0; i < 10_000; i++) {
            assertTrue(filter.mightContain("code-" + i), "false negative at " + i);
        }
    }

    @Test
    void falsePositiveRateCloseToConfigured() {
        int n = 20_000;
        BloomFilter filter = new BloomFilter(n, 0.01);
        for (int i = 0; i < n; i++) {
            filter.add("value-" + i);
        }
        int falsePositive = 0;
        int probes = 20_000;
        for (int i = 0; i < probes; i++) {
            if (filter.mightContain("absent-" + i)) {
                falsePositive++;
            }
        }
        double rate = falsePositive / (double) probes;
        // 实测应接近 1%，给 3 倍余量避免测试抖动
        assertTrue(rate < 0.03, "false positive rate too high: " + rate);
    }

    @Test
    void invalidParametersRejected() {
        org.junit.jupiter.api.Assertions.assertThrows(IllegalArgumentException.class,
                () -> new BloomFilter(0, 0.01));
        org.junit.jupiter.api.Assertions.assertThrows(IllegalArgumentException.class,
                () -> new BloomFilter(100, 1.5));
    }

    @Test
    void bitSizeGrowsWithElementCount() {
        BloomFilter small = new BloomFilter(1_000, 0.01);
        BloomFilter large = new BloomFilter(100_000, 0.01);
        assertTrue(large.getBitSize() > small.getBitSize());
        // 1% 误判率下，每个元素约需 9.6 bit，k 约等于 7
        assertEquals(7, small.getHashCount());
    }
}
