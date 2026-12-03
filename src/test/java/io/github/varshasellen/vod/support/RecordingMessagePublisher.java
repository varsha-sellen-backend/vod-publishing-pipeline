package io.github.varshasellen.vod.support;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import io.github.varshasellen.vod.messaging.AssetPublishedEvent;
import io.github.varshasellen.vod.messaging.MessagePublisher;
import io.github.varshasellen.vod.messaging.ProcessAssetMessage;

/** Records everything it is asked to send, then forwards it to the delegate if there is one. */
public class RecordingMessagePublisher implements MessagePublisher {

    private final MessagePublisher delegate;
    private final List<ProcessAssetMessage> processingJobs = new CopyOnWriteArrayList<>();
    private final List<AssetPublishedEvent> publishedEvents = new CopyOnWriteArrayList<>();

    public RecordingMessagePublisher() {
        this(null);
    }

    public RecordingMessagePublisher(MessagePublisher delegate) {
        this.delegate = delegate;
    }

    @Override
    public void sendProcessingJob(ProcessAssetMessage message) {
        processingJobs.add(message);
        if (delegate != null) {
            delegate.sendProcessingJob(message);
        }
    }

    @Override
    public void publishAssetPublished(AssetPublishedEvent event) {
        publishedEvents.add(event);
        if (delegate != null) {
            delegate.publishAssetPublished(event);
        }
    }

    public List<ProcessAssetMessage> processingJobs() {
        return List.copyOf(processingJobs);
    }

    public List<AssetPublishedEvent> publishedEvents() {
        return List.copyOf(publishedEvents);
    }
}
