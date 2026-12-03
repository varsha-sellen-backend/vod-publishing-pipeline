package io.github.varshasellen.vod.support;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

import io.github.varshasellen.vod.asset.Asset;
import io.github.varshasellen.vod.asset.Rendition;
import io.github.varshasellen.vod.transcode.Transcoder;
import io.github.varshasellen.vod.transcode.TranscodingException;

/**
 * Test transcoder: fails every attempt for a source URI containing {@value #FAIL_MARKER},
 * otherwise delegates. Counts attempts per asset so tests can assert the retry count.
 */
public class FaultInjectingTranscoder implements Transcoder {

    public static final String FAIL_MARKER = "force-failure";

    private final Transcoder delegate;
    private final Map<UUID, AtomicInteger> attempts = new ConcurrentHashMap<>();

    public FaultInjectingTranscoder(Transcoder delegate) {
        this.delegate = delegate;
    }

    @Override
    public List<Rendition> transcode(Asset asset) {
        attempts.computeIfAbsent(asset.id(), id -> new AtomicInteger()).incrementAndGet();
        if (asset.sourceUri().contains(FAIL_MARKER)) {
            throw new TranscodingException("Injected failure for asset " + asset.id());
        }
        return delegate.transcode(asset);
    }

    public int attemptsFor(UUID assetId) {
        AtomicInteger count = attempts.get(assetId);
        return count == null ? 0 : count.get();
    }
}
