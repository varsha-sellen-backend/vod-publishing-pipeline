package io.github.varshasellen.vod.asset;

import java.util.UUID;

public class AssetNotFoundException extends RuntimeException {

    private final UUID assetId;

    public AssetNotFoundException(UUID assetId) {
        super("No asset with id " + assetId);
        this.assetId = assetId;
    }

    public UUID assetId() {
        return assetId;
    }
}
