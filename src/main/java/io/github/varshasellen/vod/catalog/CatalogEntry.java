package io.github.varshasellen.vod.catalog;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Read model served by GET /catalog/{id}: one item per published asset. */
public record CatalogEntry(
        UUID assetId,
        String title,
        long version,
        List<CatalogRendition> renditions,
        Instant publishedAt) {

    public CatalogEntry {
        renditions = renditions == null ? List.of() : List.copyOf(renditions);
    }

    public record CatalogRendition(String resolution, String uri) {
    }
}
