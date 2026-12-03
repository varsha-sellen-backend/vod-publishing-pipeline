package io.github.varshasellen.vod.asset;

import static io.github.varshasellen.vod.asset.AssetStatus.FAILED;
import static io.github.varshasellen.vod.asset.AssetStatus.INGESTED;
import static io.github.varshasellen.vod.asset.AssetStatus.PROCESSING;
import static io.github.varshasellen.vod.asset.AssetStatus.PUBLISHED;
import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class AssetStatusTest {

    @ParameterizedTest(name = "{0} -> {1} allowed: {2}")
    @CsvSource({
            "INGESTED,   PROCESSING, true",
            "PROCESSING, PUBLISHED,  true",
            "PROCESSING, FAILED,     true",
            "INGESTED,   PUBLISHED,  false",
            "INGESTED,   FAILED,     false",
            "PUBLISHED,  PROCESSING, false",
            "PUBLISHED,  FAILED,     false",
            "FAILED,     PROCESSING, false",
            "PROCESSING, PROCESSING, false"
    })
    void onlyTheSpecifiedTransitionsAreAllowed(AssetStatus from, AssetStatus to, boolean allowed) {
        assertThat(from.canMoveTo(to)).isEqualTo(allowed);
    }

    @Test
    void terminalStatesHaveNoWayOut() {
        for (AssetStatus next : AssetStatus.values()) {
            assertThat(PUBLISHED.canMoveTo(next)).isFalse();
            assertThat(FAILED.canMoveTo(next)).isFalse();
        }
        assertThat(INGESTED.canMoveTo(PROCESSING)).isTrue();
    }
}
