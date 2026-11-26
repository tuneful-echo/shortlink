package com.example.shortlink;

import com.example.shortlink.codec.Base62Codec;
import com.example.shortlink.codec.CodeScrambler;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 短码混淆：必须是双射（不重不漏）且可还原，并且连续 ID 的产物看起来不连续。
 */
class CodeScramblerTest {

    @Test
    void scrambleIsReversible() {
        CodeScrambler scrambler = new CodeScrambler(6);
        for (long id = 1; id <= 10_000; id++) {
            long scrambled = scrambler.scramble(id);
            assertEquals(id, scrambler.unscramble(scrambled), "reversible failed at " + id);
        }
    }

    @Test
    void scrambleIsBijectiveForSmallRange() {
        CodeScrambler scrambler = new CodeScrambler(6);
        Set<Long> seen = new HashSet<>();
        for (long id = 1; id <= 50_000; id++) {
            assertTrue(seen.add(scrambler.scramble(id)), "duplicate output for id " + id);
        }
    }

    @Test
    void consecutiveIdsProduceNonConsecutiveCodes() {
        CodeScrambler scrambler = new CodeScrambler(6);
        long a = scrambler.scramble(1);
        long b = scrambler.scramble(2);
        assertNotEquals(a + 1, b, "短码不应与实际 ID 线性对应");
    }

    @Test
    void outputFitsConfiguredLength() {
        CodeScrambler scrambler = new CodeScrambler(6);
        long capacity = scrambler.capacity();
        assertEquals(56_800_235_584L, capacity);
        for (long id : new long[]{1, 1000, 10_000_000L, capacity - 1}) {
            String code = Base62Codec.encodeFixedLength(scrambler.scramble(id), 6);
            assertEquals(6, code.length(), "短码长度应为 6: id=" + id);
        }
    }
}
