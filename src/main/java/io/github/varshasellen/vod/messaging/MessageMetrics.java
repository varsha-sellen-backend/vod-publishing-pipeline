package io.github.varshasellen.vod.messaging;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.stereotype.Component;

/** Micrometer counters, tagged by queue: vod.messages.processed / failed / deadlettered. */
@Component
public class MessageMetrics {

    public static final String PROCESSED = "vod.messages.processed";
    public static final String FAILED = "vod.messages.failed";
    public static final String DEAD_LETTERED = "vod.messages.deadlettered";

    private final MeterRegistry registry;

    public MessageMetrics(MeterRegistry registry) {
        this.registry = registry;
    }

    public void processed(String queue) {
        counter(PROCESSED, queue).increment();
    }

    public void failed(String queue) {
        counter(FAILED, queue).increment();
    }

    public void deadLettered(String queue) {
        counter(DEAD_LETTERED, queue).increment();
    }

    /** Registers the counters at zero so they show up in /actuator/metrics before traffic. */
    public void register(String queue) {
        counter(PROCESSED, queue);
        counter(FAILED, queue);
        counter(DEAD_LETTERED, queue);
    }

    private Counter counter(String name, String queue) {
        return Counter.builder(name).tag("queue", queue).register(registry);
    }
}
