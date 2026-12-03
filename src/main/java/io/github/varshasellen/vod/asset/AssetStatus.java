package io.github.varshasellen.vod.asset;

/**
 * Lifecycle of an asset. Allowed transitions:
 * INGESTED -> PROCESSING -> PUBLISHED, and PROCESSING -> FAILED.
 */
public enum AssetStatus {
    INGESTED,
    PROCESSING,
    PUBLISHED,
    FAILED;

    public boolean canMoveTo(AssetStatus next) {
        return switch (this) {
            case INGESTED -> next == PROCESSING;
            case PROCESSING -> next == PUBLISHED || next == FAILED;
            case PUBLISHED, FAILED -> false;
        };
    }
}
