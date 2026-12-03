package io.github.varshasellen.vod.support;

import java.time.Instant;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import io.github.varshasellen.vod.asset.ProcessedMessageStore;

public class InMemoryProcessedMessageStore implements ProcessedMessageStore {

    private final Set<UUID> processed = ConcurrentHashMap.newKeySet();

    @Override
    public boolean isProcessed(UUID messageId) {
        return processed.contains(messageId);
    }

    @Override
    public void markProcessed(UUID messageId, UUID assetId, Instant at) {
        processed.add(messageId);
    }
}
