package io.github.varshasellen.vod.support;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import io.github.varshasellen.vod.asset.Asset;
import io.github.varshasellen.vod.asset.AssetStatus;
import io.github.varshasellen.vod.asset.AssetStore;
import io.github.varshasellen.vod.asset.Rendition;

/** Same contract as JdbcAssetStore, including conditional transitions and unique renditions. */
public class InMemoryAssetStore implements AssetStore {

    private final Map<UUID, Asset> assets = new ConcurrentHashMap<>();
    private final Map<UUID, List<Rendition>> renditions = new ConcurrentHashMap<>();

    @Override
    public void insert(Asset asset) {
        assets.put(asset.id(), asset);
    }

    @Override
    public Optional<Asset> find(UUID id) {
        return Optional.ofNullable(assets.get(id));
    }

    @Override
    public List<Rendition> renditionsOf(UUID assetId) {
        return List.copyOf(renditions.getOrDefault(assetId, List.of()));
    }

    @Override
    public synchronized boolean transition(UUID id, AssetStatus from, AssetStatus to, Instant at) {
        if (!from.canMoveTo(to)) {
            throw new IllegalStateException("Transition " + from + " -> " + to + " is not allowed");
        }
        Asset current = assets.get(id);
        if (current == null || current.status() != from) {
            return false;
        }
        assets.put(id, new Asset(id, current.title(), current.sourceUri(), to, current.version() + 1,
                current.createdAt(), at));
        return true;
    }

    @Override
    public synchronized boolean publish(UUID id, List<Rendition> newRenditions, Instant at) {
        List<Rendition> stored = renditions.computeIfAbsent(id, k -> new ArrayList<>());
        for (Rendition r : newRenditions) {
            boolean exists = stored.stream().anyMatch(s -> s.resolution().equals(r.resolution()));
            if (!exists) {
                stored.add(r);
            }
        }
        return transition(id, AssetStatus.PROCESSING, AssetStatus.PUBLISHED, at);
    }
}
