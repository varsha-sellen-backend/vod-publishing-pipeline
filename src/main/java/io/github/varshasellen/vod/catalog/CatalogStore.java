package io.github.varshasellen.vod.catalog;

import java.util.Optional;
import java.util.UUID;

/** Storage port for the catalog read model. */
public interface CatalogStore {

    /**
     * Stores the entry only if there is none yet or the stored version is lower.
     *
     * @return true if stored, false if an equal or newer version was already there
     */
    boolean saveIfNewer(CatalogEntry entry);

    Optional<CatalogEntry> find(UUID assetId);
}
