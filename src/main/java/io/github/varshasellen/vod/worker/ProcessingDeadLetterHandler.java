package io.github.varshasellen.vod.worker;

import java.time.Clock;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.varshasellen.vod.asset.AssetStatus;
import io.github.varshasellen.vod.asset.AssetStore;
import io.github.varshasellen.vod.messaging.MessageHandler;
import io.github.varshasellen.vod.messaging.MessageMetrics;
import io.github.varshasellen.vod.messaging.ProcessAssetMessage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * Reads the processing DLQ. A message lands here after its last failed attempt (SQS redrive)
 * or straight away if it is poison. If it names a known asset that is still PROCESSING,
 * the asset becomes FAILED. Takes the raw body, because poison messages cannot be parsed.
 */
@Component
public class ProcessingDeadLetterHandler implements MessageHandler<String> {

    private static final Logger log = LoggerFactory.getLogger(ProcessingDeadLetterHandler.class);

    private final AssetStore assets;
    private final ObjectMapper json;
    private final MessageMetrics metrics;
    private final Clock clock;

    public ProcessingDeadLetterHandler(AssetStore assets, ObjectMapper json, MessageMetrics metrics, Clock clock) {
        this.assets = assets;
        this.json = json;
        this.metrics = metrics;
        this.clock = clock;
    }

    @Override
    public void handle(String body) {
        metrics.deadLettered("processing");
        ProcessAssetMessage message;
        try {
            message = json.readValue(body, ProcessAssetMessage.class);
        } catch (Exception e) {
            log.warn("Dead-lettered unreadable processing message, nothing to mark as FAILED");
            return;
        }
        boolean failed = assets.transition(message.assetId(), AssetStatus.PROCESSING, AssetStatus.FAILED,
                clock.instant());
        log.warn("Dead-lettered processing message {} for asset {}, marked FAILED: {}",
                message.messageId(), message.assetId(), failed);
    }
}
