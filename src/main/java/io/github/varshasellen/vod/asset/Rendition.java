package io.github.varshasellen.vod.asset;

import java.time.Instant;
import java.util.UUID;

public record Rendition(
        UUID id,
        UUID assetId,
        String resolution,
        int width,
        int height,
        int bitrateKbps,
        String uri,
        Instant createdAt) {
}
