package io.github.varshasellen.vod.messaging;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.List;

import org.junit.jupiter.api.Test;

class RetryPolicyTest {

    private final RetryPolicy policy = new RetryPolicy(3, List.of(Duration.ofSeconds(5), Duration.ofSeconds(20)));

    @Test
    void backsOffMoreAfterEachFailedAttempt() {
        assertThat(policy.delayAfterFailure(1)).isEqualTo(Duration.ofSeconds(5));
        assertThat(policy.delayAfterFailure(2)).isEqualTo(Duration.ofSeconds(20));
    }

    @Test
    void releasesTheMessageImmediatelyAfterTheLastAttemptSoSqsCanDeadLetterIt() {
        assertThat(policy.delayAfterFailure(3)).isEqualTo(Duration.ZERO);
        assertThat(policy.delayAfterFailure(7)).isEqualTo(Duration.ZERO);
    }

    @Test
    void reusesTheLastDelayWhenThereAreMoreAttemptsThanDelays() {
        RetryPolicy longer = new RetryPolicy(5, List.of(Duration.ofSeconds(1), Duration.ofSeconds(2)));
        assertThat(longer.delayAfterFailure(4)).isEqualTo(Duration.ofSeconds(2));
    }
}
