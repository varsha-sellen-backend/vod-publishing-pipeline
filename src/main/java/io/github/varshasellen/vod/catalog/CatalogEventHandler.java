package io.github.varshasellen.vod.catalog;

import io.github.varshasellen.vod.catalog.CatalogEntry.CatalogRendition;
import io.github.varshasellen.vod.messaging.AssetPublishedEvent;
import io.github.varshasellen.vod.messaging.MessageHandler;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * Projects AssetPublished events into the catalog. An event whose version is equal to or
 * older than the stored one is a duplicate or arrived out of order: it is dropped, and the
 * message is still acknowledged.
 */
@Component
public class CatalogEventHandler implements MessageHandler<AssetPublishedEvent> {

    private static final Logger log = LoggerFactory.getLogger(CatalogEventHandler.class);

    private final CatalogStore catalog;

    public CatalogEventHandler(CatalogStore catalog) {
        this.catalog = catalog;
    }

    @Override
    public void handle(AssetPublishedEvent event) {
        CatalogEntry entry = new CatalogEntry(
                event.assetId(),
                event.title(),
                event.version(),
                event.renditions().stream().map(r -> new CatalogRendition(r.resolution(), r.uri())).toList(),
                event.publishedAt());
        if (catalog.saveIfNewer(entry)) {
            log.info("Catalog updated for asset {} at version {}", event.assetId(), event.version());
        } else {
            log.info("Ignored stale event {} for asset {} at version {}",
                    event.eventId(), event.assetId(), event.version());
        }
    }
}
