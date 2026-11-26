package com.example.shortlink;

import com.example.shortlink.codec.Base62Codec;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Base62 编解码：往返一致、已知值、非法字符、定长补齐。
 */
class Base62CodecTest {

    @Test
    void encodeDecodeRoundTrip() {
        for (long v : new long[]{0, 1, 61, 62, 63, 3843, 238327, 1_000_000L, 56_800_235_583L}) {
            String code = Base62Codec.encode(v);
            assertEquals(v, Base62Codec.decode(code), "round trip failed for " + v);
        }
    }

    @Test
    void knownValues() {
        // 字符表以 0 开头：0-9 是 0..9，A-Z 是 10..35，a-z 是 36..61
        assertEquals("0", Base62Codec.encode(0));
        assertEquals("1", Base62Codec.encode(1));
        assertEquals("A", Base62Codec.encode(10));
        assertEquals("Z", Base62Codec.encode(35));
        assertEquals("a", Base62Codec.encode(36));
        assertEquals("z", Base62Codec.encode(61));
        assertEquals("10", Base62Codec.encode(62));
        assertEquals("11", Base62Codec.encode(63));
    }

    @Test
    void fixedLengthPadsWithLeadingZeroChar() {
        assertEquals("00000z", Base62Codec.encodeFixedLength(61, 6));
        assertEquals("000001", Base62Codec.encodeFixedLength(1, 6));
        // 超出长度时不截断
        assertEquals("zzz", Base62Codec.encodeFixedLength(Base62Codec.decode("zzz"), 3));
    }

    @Test
    void invalidInputRejected() {
        assertFalse(Base62Codec.isValid("abc-def"));
        assertFalse(Base62Codec.isValid(""));
        assertFalse(Base62Codec.isValid(null));
        assertTrue(Base62Codec.isValid("Ab3Z9"));
        assertThrows(IllegalArgumentException.class, () -> Base62Codec.decode("abc-def"));
        assertThrows(IllegalArgumentException.class, () -> Base62Codec.encode(-1));
    }
}
