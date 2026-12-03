package io.github.varshasellen.vod.messaging;

/** Outbound messaging port. The AWS implementation is the only one in main code. */
public interface MessagePublisher {

    void sendProcessingJob(ProcessAssetMessage message);

    void publishAssetPublished(AssetPublishedEvent event);
}
