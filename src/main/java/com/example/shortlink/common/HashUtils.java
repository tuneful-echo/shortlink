package com.example.shortlink.common;

/**
 * 通用 64 位哈希（FNV-1a），供布隆过滤器与 HyperLogLog 复用。
 *
 * <p>选 FNV-1a 的原因：无需额外依赖、实现简单、分布足够均匀，
 * 布隆过滤器和 HLL 都只需要"均匀"而不是"抗碰撞"。</p>
 */
public final class HashUtils {

    private static final long FNV_OFFSET_BASIS = 0xcbf29ce484222325L;
    private static final long FNV_PRIME = 0x100000001b3L;

    private HashUtils() {
    }

    /**
     * @param seed 不同 seed 得到不同哈希流，用于布隆过滤器构造多重哈希
     */
    public static long fnv1a64(String value, long seed) {
        long hash = FNV_OFFSET_BASIS ^ seed;
        for (int i = 0; i < value.length(); i++) {
            hash ^= value.charAt(i);
            hash *= FNV_PRIME;
        }
        // 再做一次扰动，避免低比特位分布不均
        hash ^= hash >>> 33;
        hash *= 0xff51afd7ed558ccdL;
        hash ^= hash >>> 33;
        return hash;
    }
}
