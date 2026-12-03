package io.github.varshasellen.vod.worker;

import java.time.Clock;
import java.util.List;
import java.util.UUID;

import io.github.varshasellen.vod.asset.Asset;
import io.github.varshasellen.vod.asset.AssetStatus;
import io.github.varshasellen.vod.asset.AssetStore;
import io.github.varshasellen.vod.asset.ProcessedMessageStore;
import io.github.varshasellen.vod.asset.Rendition;
import io.github.varshasellen.vod.messaging.AssetPublishedEvent;
import io.github.varshasellen.vod.messaging.AssetPublishedEvent.PublishedRendition;
import io.github.varshasellen.vod.messaging.MessageHandler;
import io.github.varshasellen.vod.messaging.MessagePublisher;
import io.github.varshasellen.vod.messaging.PoisonMessageException;
import io.github.varshasellen.vod.messaging.ProcessAssetMessage;
import io.github.varshasellen.vod.transcode.Transcoder;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * Processes one asset. Every step is safe to repeat, because SQS delivers at least once:
 * <ol>
 *   <li>a messageId already in processed_messages is skipped</li>
 *   <li>status changes are conditional updates, so a repeat changes nothing</li>
 *   <li>renditions have a unique (asset, resolution) key</li>
 *   <li>the SNS event is sent after the commit; if it fails the message is retried and the
 *       event is sent again, and the catalog drops the duplicate by version</li>
 * </ol>
 */
@Component
public class ProcessAssetHandler implements MessageHandler<ProcessAssetMessage> {

    private static final Logger log = LoggerFactory.getLogger(ProcessAssetHandler.class);

    private final AssetStore assets;
    private final ProcessedMessageStore processedMessages;
    private final Transcoder transcoder;
    private final MessagePublisher publisher;
    private final Clock clock;

    public ProcessAssetHandler(AssetStore assets, ProcessedMessageStore processedMessages, Transcoder transcoder,
                               MessagePublisher publisher, Clock clock) {
        this.assets = assets;
        this.processedMessages = processedMessages;
        this.transcoder = transcoder;
        this.publisher = publisher;
        this.clock = clock;
    }

    @Override
    public void handle(ProcessAssetMessage message) {
        UUID assetId = message.assetId();
        if (processedMessages.isProcessed(message.messageId())) {
            log.info("Message {} for asset {} already processed, skipping", message.messageId(), assetId);
            return;
        }
        Asset asset = assets.find(assetId)
                .orElseThrow(() -> new PoisonMessageException("Unknown asset " + assetId));

        if (asset.status() == AssetStatus.FAILED) {
            log.info("Asset {} is FAILED, ignoring late message {}", assetId, message.messageId());
            processedMessages.markProcessed(message.messageId(), assetId, clock.instant());
            return;
        }
        if (asset.status() == AssetStatus.INGESTED) {
            assets.transition(assetId, AssetStatus.INGESTED, AssetStatus.PROCESSING, clock.instant());
        }
        if (asset.status() != AssetStatus.PUBLISHED) {
            List<Rendition> renditions = transcoder.transcode(asset);
            assets.publish(assetId, renditions, clock.instant());
        }

        Asset current = assets.find(assetId).orElseThrow();
        if (current.status() == AssetStatus.PUBLISHED) {
            publisher.publishAssetPublished(toEvent(current, assets.renditionsOf(assetId)));
        }
        processedMessages.markProcessed(message.messageId(), assetId, clock.instant());
    }

    private AssetPublishedEvent toEvent(Asset asset, List<Rendition> renditions) {
        return new AssetPublishedEvent(
                UUID.randomUUID(),
                asset.id(),
                asset.title(),
                asset.version(),
                renditions.stream().map(r -> new PublishedRendition(r.resolution(), r.uri())).toList(),
                asset.updatedAt());
    }
}
