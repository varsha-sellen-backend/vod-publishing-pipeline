package io.github.varshasellen.vod.worker;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.UUID;

import io.github.varshasellen.vod.asset.Asset;
import io.github.varshasellen.vod.asset.AssetStatus;
import io.github.varshasellen.vod.messaging.AssetPublishedEvent;
import io.github.varshasellen.vod.messaging.PoisonMessageException;
import io.github.varshasellen.vod.messaging.ProcessAssetMessage;
import io.github.varshasellen.vod.support.FaultInjectingTranscoder;
import io.github.varshasellen.vod.support.InMemoryAssetStore;
import io.github.varshasellen.vod.support.InMemoryProcessedMessageStore;
import io.github.varshasellen.vod.support.RecordingMessagePublisher;
import io.github.varshasellen.vod.transcode.MockTranscoder;
import io.github.varshasellen.vod.transcode.TranscodingException;
import org.junit.jupiter.api.Test;

/** Fast checks of the handler's idempotency rules, without Docker. */
class ProcessAssetHandlerTest {

    private static final Instant NOW = Instant.parse("2026-12-03T10:00:00Z");

    private final Clock clock = Clock.fixed(NOW, ZoneOffset.UTC);
    private final InMemoryAssetStore assets = new InMemoryAssetStore();
    private final InMemoryProcessedMessageStore processed = new InMemoryProcessedMessageStore();
    private final FaultInjectingTranscoder transcoder = new FaultInjectingTranscoder(new MockTranscoder(clock));
    private final RecordingMessagePublisher publisher = new RecordingMessagePublisher();
    private final ProcessAssetHandler handler =
            new ProcessAssetHandler(assets, processed, transcoder, publisher, clock);

    @Test
    void publishesTheAssetWithTwoRenditionsAndAVersionedEvent() {
        UUID assetId = ingested("s3://ingest/final.mp4");

        handler.handle(new ProcessAssetMessage(UUID.randomUUID(), assetId));

        Asset asset = assets.find(assetId).orElseThrow();
        assertThat(asset.status()).isEqualTo(AssetStatus.PUBLISHED);
        assertThat(asset.version()).isEqualTo(2);
        assertThat(assets.renditionsOf(assetId)).extracting("resolution").containsExactly("720p", "1080p");

        AssetPublishedEvent event = publisher.publishedEvents().getFirst();
        assertThat(event.assetId()).isEqualTo(assetId);
        assertThat(event.version()).isEqualTo(2);
        assertThat(event.renditions()).hasSize(2);
        assertThat(event.publishedAt()).isEqualTo(NOW);
    }

    @Test
    void theSameMessageTwiceChangesNothingTheSecondTime() {
        UUID assetId = ingested("s3://ingest/final.mp4");
        ProcessAssetMessage message = new ProcessAssetMessage(UUID.randomUUID(), assetId);

        handler.handle(message);
        handler.handle(message);

        assertThat(assets.renditionsOf(assetId)).hasSize(2);
        assertThat(assets.find(assetId).orElseThrow().version()).isEqualTo(2);
        assertThat(transcoder.attemptsFor(assetId)).isEqualTo(1);
        assertThat(publisher.publishedEvents()).hasSize(1);
    }

    @Test
    void aSecondMessageForAnAlreadyPublishedAssetOnlyRepublishesTheEvent() {
        UUID assetId = ingested("s3://ingest/final.mp4");
        handler.handle(new ProcessAssetMessage(UUID.randomUUID(), assetId));

        handler.handle(new ProcessAssetMessage(UUID.randomUUID(), assetId));

        assertThat(assets.renditionsOf(assetId)).hasSize(2);
        assertThat(assets.find(assetId).orElseThrow().version()).isEqualTo(2);
        assertThat(transcoder.attemptsFor(assetId)).isEqualTo(1);
        assertThat(publisher.publishedEvents()).extracting(AssetPublishedEvent::version).containsExactly(2L, 2L);
    }

    @Test
    void aFailedAttemptLeavesTheAssetProcessingSoTheRetryCanContinue() {
        UUID assetId = ingested("s3://ingest/" + FaultInjectingTranscoder.FAIL_MARKER + ".mp4");
        ProcessAssetMessage message = new ProcessAssetMessage(UUID.randomUUID(), assetId);

        assertThatThrownBy(() -> handler.handle(message)).isInstanceOf(TranscodingException.class);
        assertThatThrownBy(() -> handler.handle(message)).isInstanceOf(TranscodingException.class);

        Asset asset = assets.find(assetId).orElseThrow();
        assertThat(asset.status()).isEqualTo(AssetStatus.PROCESSING);
        assertThat(asset.version()).isEqualTo(1);
        assertThat(processed.isProcessed(message.messageId())).isFalse();
        assertThat(publisher.publishedEvents()).isEmpty();
    }

    @Test
    void anUnknownAssetIsAPoisonMessage() {
        ProcessAssetMessage message = new ProcessAssetMessage(UUID.randomUUID(), UUID.randomUUID());

        assertThatThrownBy(() -> handler.handle(message)).isInstanceOf(PoisonMessageException.class);
    }

    @Test
    void aLateMessageForAFailedAssetIsIgnored() {
        UUID assetId = ingested("s3://ingest/final.mp4");
        assets.transition(assetId, AssetStatus.INGESTED, AssetStatus.PROCESSING, NOW);
        assets.transition(assetId, AssetStatus.PROCESSING, AssetStatus.FAILED, NOW);

        handler.handle(new ProcessAssetMessage(UUID.randomUUID(), assetId));

        assertThat(assets.find(assetId).orElseThrow().status()).isEqualTo(AssetStatus.FAILED);
        assertThat(transcoder.attemptsFor(assetId)).isZero();
        assertThat(publisher.publishedEvents()).isEmpty();
    }

    private UUID ingested(String sourceUri) {
        UUID id = UUID.randomUUID();
        assets.insert(Asset.ingested(id, "Match highlights", sourceUri, NOW));
        return id;
    }
}
