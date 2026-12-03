package io.github.varshasellen.vod.messaging;

import java.util.UUID;

/** Body of a message on the processing queue. */
public record ProcessAssetMessage(UUID messageId, UUID assetId) {

    public ProcessAssetMessage {
        if (messageId == null || assetId == null) {
            throw new IllegalArgumentException("messageId and assetId are required");
        }
    }
}
