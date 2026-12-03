package io.github.varshasellen.vod.asset;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Storage port for the asset write model. */
public interface AssetStore {

    void insert(Asset asset);

    Optional<Asset> find(UUID id);

    List<Rendition> renditionsOf(UUID assetId);

    /**
     * Moves the asset from {@code from} to {@code to} only if it is still in {@code from}.
     *
     * @return true if this call changed the status, false if the asset was not in {@code from}
     * @throws IllegalStateException if the transition is not allowed by {@link AssetStatus}
     */
    boolean transition(UUID id, AssetStatus from, AssetStatus to, Instant at);

    /**
     * Stores the renditions (ignoring ones that already exist) and moves the asset
     * from PROCESSING to PUBLISHED, in one transaction.
     *
     * @return true if this call published the asset
     */
    boolean publish(UUID id, List<Rendition> renditions, Instant at);
}
