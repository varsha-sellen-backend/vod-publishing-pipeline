package io.github.varshasellen.vod.asset;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** API representation of an asset with its renditions. */
public record AssetView(
        UUID id,
        String title,
        String sourceUri,
        AssetStatus status,
        long version,
        List<RenditionView> renditions,
        Instant createdAt,
        Instant updatedAt) {

    public record RenditionView(String resolution, int width, int height, int bitrateKbps, String uri) {

        public static RenditionView of(Rendition r) {
            return new RenditionView(r.resolution(), r.width(), r.height(), r.bitrateKbps(), r.uri());
        }
    }

    public static AssetView of(Asset asset, List<Rendition> renditions) {
        return new AssetView(
                asset.id(),
                asset.title(),
                asset.sourceUri(),
                asset.status(),
                asset.version(),
                renditions.stream().map(RenditionView::of).toList(),
                asset.createdAt(),
                asset.updatedAt());
    }
}
