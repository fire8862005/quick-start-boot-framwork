package org.dw.ratelimit;

import java.time.Duration;

/** resetAfter 表示当前窗口剩余时间；拒绝时可作为 Retry-After 的依据。 */
public record RateLimitResult(boolean allowed, long remaining, Duration resetAfter) {
}
