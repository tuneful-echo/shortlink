package com.example.shortlink.bloom;

import com.example.shortlink.common.HashUtils;

import java.util.concurrent.atomic.AtomicLongArray;

/**
 * 布隆过滤器（Bloom Filter）手写实现，用于在查缓存之前挡掉大量"根本不存在的短码"请求，
 * 也就是常说的"缓存穿透"。
 *
 * <p>核心参数由期望元素数 n 与误判率 p 推导：</p>
 * <pre>
 *   m（比特数） = -n * ln(p) / (ln2)^2
 *   k（哈希次数） = (m / n) * ln2
 * </pre>
 *
 * <p>实现要点：</p>
 * <ul>
 *   <li>用 {@link AtomicLongArray} 存位图，按 64 bit 一个 word 拆开；
 *       写入用 CAS 的 {@code updateAndGet}，读用 {@code get}，
 *       避免 {@link java.util.BitSet} 在并发 set 时丢位（丢位会造成假阴性，比误判更严重）。</li>
 *   <li>多重哈希用 double hashing：{@code h(i) = h1 + i*h2}，只需算两次哈希。</li>
 *   <li><strong>只能判"一定不存在"和"可能存在"</strong>，不能删除元素（要删除得用计数布隆过滤器）。</li>
 * </ul>
 */
public class BloomFilter {

    private final AtomicLongArray words;
    private final int bitSize;
    private final int hashCount;
    private final int expectedInsertions;

    public BloomFilter(int expectedInsertions, double falsePositiveRate) {
        if (expectedInsertions <= 0) {
            throw new IllegalArgumentException("expectedInsertions must be positive");
        }
        if (falsePositiveRate <= 0 || falsePositiveRate >= 1) {
            throw new IllegalArgumentException("falsePositiveRate must be in (0, 1)");
        }
        double ln2 = Math.log(2);
        int m = (int) Math.ceil(-expectedInsertions * Math.log(falsePositiveRate) / (ln2 * ln2));
        // 位图按 64 位对齐，避免整除时丢掉尾部
        this.bitSize = Math.max(64, ((m + 63) / 64) * 64);
        this.hashCount = Math.max(1, (int) Math.round((double) bitSize / expectedInsertions * ln2));
        this.words = new AtomicLongArray(bitSize / 64);
        this.expectedInsertions = expectedInsertions;
    }

    public void add(String key) {
        long h1 = HashUtils.fnv1a64(key, 0x9e3779b97f4a7c15L);
        long h2 = HashUtils.fnv1a64(key, 0x632be59bd9b4e019L) | 1L;
        for (int i = 0; i < hashCount; i++) {
            int bit = bitIndex(h1, h2, i);
            int wordIndex = bit >>> 6;
            long mask = 1L << (bit & 63);
            words.updateAndGet(wordIndex, w -> w | mask);
        }
    }

    public boolean mightContain(String key) {
        long h1 = HashUtils.fnv1a64(key, 0x9e3779b97f4a7c15L);
        long h2 = HashUtils.fnv1a64(key, 0x632be59bd9b4e019L) | 1L;
        for (int i = 0; i < hashCount; i++) {
            int bit = bitIndex(h1, h2, i);
            long word = words.get(bit >>> 6);
            if ((word & (1L << (bit & 63))) == 0) {
                return false;
            }
        }
        return true;
    }

    private int bitIndex(long h1, long h2, int i) {
        long combined = h1 + (long) i * h2;
        return (int) ((combined & Long.MAX_VALUE) % bitSize);
    }

    public int getBitSize() {
        return bitSize;
    }

    public int getHashCount() {
        return hashCount;
    }

    public int getExpectedInsertions() {
        return expectedInsertions;
    }

    /** 已置位的比特数量，用于观察位图填充情况是否接近预期 */
    public long countSetBits() {
        long total = 0;
        for (int i = 0; i < words.length(); i++) {
            total += Long.bitCount(words.get(i));
        }
        return total;
    }
}
