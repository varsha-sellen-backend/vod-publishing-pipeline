package io.github.varshasellen.vod.messaging;

import java.time.Duration;
import java.util.List;

/**
 * Backoff between attempts. SQS owns the attempt count (ApproximateReceiveCount) and the
 * move to the DLQ (maxReceiveCount); this class only decides how long a failed message
 * stays invisible before the next attempt.
 */
public record RetryPolicy(int maxAttempts, List<Duration> backoff) {

    public RetryPolicy {
        if (maxAttempts < 1) {
            throw new IllegalArgumentException("maxAttempts must be at least 1");
        }
        backoff = backoff == null || backoff.isEmpty() ? List.of(Duration.ZERO) : List.copyOf(backoff);
    }

    /**
     * @param receiveCount how many times the message has been received, starting at 1
     * @return visibility delay before the next attempt; zero after the last attempt so
     *         SQS moves the message to the DLQ on its next receive
     */
    public Duration delayAfterFailure(int receiveCount) {
        if (receiveCount >= maxAttempts) {
            return Duration.ZERO;
        }
        int index = Math.min(Math.max(receiveCount, 1) - 1, backoff.size() - 1);
        return backoff.get(index);
    }
}
