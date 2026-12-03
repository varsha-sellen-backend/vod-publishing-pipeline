package io.github.varshasellen.vod.asset;

import java.time.Instant;
import java.util.UUID;

/** Remembers which messageIds were already handled, so redelivery is a no-op. */
public interface ProcessedMessageStore {

    boolean isProcessed(UUID messageId);

    void markProcessed(UUID messageId, UUID assetId, Instant at);
}
