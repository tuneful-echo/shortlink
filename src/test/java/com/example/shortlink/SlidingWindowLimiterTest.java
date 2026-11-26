package com.example.shortlink;

import com.example.shortlink.config.ShortLinkProperties;
import com.example.shortlink.limiter.SlidingWindowLimiter;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 滑动窗口限流：同一 key 超阈值被拒，不同 key 互不影响。
 */
class SlidingWindowLimiterTest {

    private SlidingWindowLimiter limiterWithLimit(int limit) {
        ShortLinkProperties properties = new ShortLinkProperties();
        properties.setLimitQps(limit);
        return new SlidingWindowLimiter(properties);
    }

    @Test
    void rejectsRequestsBeyondLimit() {
        SlidingWindowLimiter limiter = limiterWithLimit(5);
        for (int i = 0; i < 5; i++) {
            assertTrue(limiter.tryAcquire("1.1.1.1"), "request " + i + " should pass");
        }
        assertFalse(limiter.tryAcquire("1.1.1.1"), "6th request should be limited");
    }

    @Test
    void differentKeysAreIndependent() {
        SlidingWindowLimiter limiter = limiterWithLimit(3);
        for (int i = 0; i < 3; i++) {
            assertTrue(limiter.tryAcquire("2.2.2.2"));
        }
        assertFalse(limiter.tryAcquire("2.2.2.2"));
        // 另一个 IP 不受影响
        assertTrue(limiter.tryAcquire("3.3.3.3"));
    }

    @Test
    void windowRecoversAfterOneSecond() throws InterruptedException {
        SlidingWindowLimiter limiter = limiterWithLimit(2);
        assertTrue(limiter.tryAcquire("4.4.4.4"));
        assertTrue(limiter.tryAcquire("4.4.4.4"));
        assertFalse(limiter.tryAcquire("4.4.4.4"));
        Thread.sleep(1100L);
        assertTrue(limiter.tryAcquire("4.4.4.4"), "should recover after window slides");
    }
}
