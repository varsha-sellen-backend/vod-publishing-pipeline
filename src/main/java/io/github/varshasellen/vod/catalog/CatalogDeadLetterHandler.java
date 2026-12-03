package io.github.varshasellen.vod.catalog;

import io.github.varshasellen.vod.messaging.MessageHandler;
import io.github.varshasellen.vod.messaging.MessageMetrics;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/** Counts and logs catalog events that could not be projected. Replay is a manual decision. */
@Component
public class CatalogDeadLetterHandler implements MessageHandler<String> {

    private static final Logger log = LoggerFactory.getLogger(CatalogDeadLetterHandler.class);

    private final MessageMetrics metrics;

    public CatalogDeadLetterHandler(MessageMetrics metrics) {
        this.metrics = metrics;
    }

    @Override
    public void handle(String body) {
        metrics.deadLettered("catalog");
        log.error("Dead-lettered catalog event ({} chars), needs manual replay", body.length());
    }
}
