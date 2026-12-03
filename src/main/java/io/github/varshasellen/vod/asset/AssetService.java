package io.github.varshasellen.vod.asset;

import java.time.Clock;
import java.util.List;
import java.util.UUID;

import io.github.varshasellen.vod.messaging.MessagePublisher;
import io.github.varshasellen.vod.messaging.ProcessAssetMessage;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AssetService {

    private final AssetStore assets;
    private final MessagePublisher publisher;
    private final Clock clock;

    public AssetService(AssetStore assets, MessagePublisher publisher, Clock clock) {
        this.assets = assets;
        this.publisher = publisher;
        this.clock = clock;
    }

    /**
     * Stores the asset and queues one processing message. The send happens inside the
     * transaction: if SQS is unavailable the insert is rolled back and the client can retry.
     */
    @Transactional
    public AssetView register(String title, String sourceUri) {
        Asset asset = Asset.ingested(UUID.randomUUID(), title, sourceUri, clock.instant());
        assets.insert(asset);
        publisher.sendProcessingJob(new ProcessAssetMessage(UUID.randomUUID(), asset.id()));
        return AssetView.of(asset, List.of());
    }

    public AssetView get(UUID id) {
        Asset asset = assets.find(id).orElseThrow(() -> new AssetNotFoundException(id));
        return AssetView.of(asset, assets.renditionsOf(id));
    }
}
