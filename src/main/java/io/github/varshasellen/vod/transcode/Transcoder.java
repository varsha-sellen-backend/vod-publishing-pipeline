package io.github.varshasellen.vod.transcode;

import java.util.List;

import io.github.varshasellen.vod.asset.Asset;
import io.github.varshasellen.vod.asset.Rendition;

/** Produces the renditions of an asset. Throws on failure; the caller decides about retries. */
public interface Transcoder {

    List<Rendition> transcode(Asset asset);
}
