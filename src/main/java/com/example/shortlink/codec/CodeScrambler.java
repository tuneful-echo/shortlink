package com.example.shortlink.codec;

import java.math.BigInteger;

/**
 * 短码混淆器：把连续的自增 ID 打散成看起来随机的数字，再交给 Base62 编码。
 *
 * <p>为什么需要？号段发号器产出的是连续 ID（1、2、3…），如果直接 Base62，
 * 短码就是 000001、000002…，别人写个循环就能把全站短链遍历一遍。
 * 用穷举量级 O(62^6) 其实也走不完，但至少不该让人一眼看出规律。</p>
 *
 * <p>做法：在模 {@code N = 62^length} 的空间内做一次仿射变换
 * {@code f(x) = (a * x + b) mod N}。只要 {@code a} 与 {@code N} 互质，
 * 这个映射就是双射（不重不漏），并且有逆元 {@code a^-1} 可以还原。
 * 选 {@code a} 为大质数，{@code N} 只有 2 和 31 两个质因子，天然互质。</p>
 *
 * <p>注意：这是"防遍历"而不是"防猜测"。真正的安全场景（支付、隐私链接）
 * 应该用不可逆的随机 token（例如 128 bit 随机串）而不是可逆混淆。</p>
 */
public final class CodeScrambler {

    private static final BigInteger BASE = BigInteger.valueOf(62);
    private static final BigInteger MULTIPLIER = BigInteger.valueOf(1_000_003L);
    private static final BigInteger OFFSET = BigInteger.valueOf(7_654_321L);

    private final BigInteger modulus;
    private final BigInteger inverse;

    public CodeScrambler(int codeLength) {
        if (codeLength <= 0 || codeLength > 10) {
            throw new IllegalArgumentException("codeLength must be in [1, 10]");
        }
        this.modulus = BASE.pow(codeLength);
        this.inverse = MULTIPLIER.modInverse(modulus);
    }

    /** 原始 ID -> 打散后的数值（仍在 [0, N) 内，长度不变） */
    public long scramble(long id) {
        return BigInteger.valueOf(id).multiply(MULTIPLIER).add(OFFSET).mod(modulus).longValue();
    }

    /** 打散后的数值 -> 原始 ID，用于反查/排查 */
    public long unscramble(long scrambled) {
        return BigInteger.valueOf(scrambled).subtract(OFFSET).multiply(inverse).mod(modulus).longValue();
    }

    /** 该长度下可容纳的短码总数 */
    public long capacity() {
        return modulus.longValue();
    }
}
