package io.github.varshasellen.vod.transcode;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import io.github.varshasellen.vod.asset.Asset;
import io.github.varshasellen.vod.asset.Rendition;
import org.springframework.stereotype.Component;

/**
 * Stand-in for a real transcoder (MediaConvert, ffmpeg workers). It returns the two
 * renditions the spec asks for, with HLS manifest URIs derived from the asset id.
 */
@Component
public class MockTranscoder implements Transcoder {

    private record Profile(String resolution, int width, int height, int bitrateKbps) {
    }

    private static final List<Profile> PROFILES = List.of(
            new Profile("720p", 1280, 720, 3_000),
            new Profile("1080p", 1920, 1080, 6_000));

    private final Clock clock;

    public MockTranscoder(Clock clock) {
        this.clock = clock;
    }

    @Override
    public List<Rendition> transcode(Asset asset) {
        Instant now = clock.instant();
        return PROFILES.stream()
                .map(p -> new Rendition(
                        UUID.randomUUID(),
                        asset.id(),
                        p.resolution(),
                        p.width(),
                        p.height(),
                        p.bitrateKbps(),
                        "s3://vod-renditions/" + asset.id() + "/" + p.resolution() + "/index.m3u8",
                        now))
                .toList();
    }
}
