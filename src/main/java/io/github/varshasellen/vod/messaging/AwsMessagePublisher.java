package io.github.varshasellen.vod.messaging;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.varshasellen.vod.config.AwsResources;
import org.springframework.stereotype.Component;
import software.amazon.awssdk.services.sns.SnsClient;
import software.amazon.awssdk.services.sqs.SqsClient;

@Component
public class AwsMessagePublisher implements MessagePublisher {

    private final SqsClient sqs;
    private final SnsClient sns;
    private final AwsResources resources;
    private final ObjectMapper json;

    public AwsMessagePublisher(SqsClient sqs, SnsClient sns, AwsResources resources, ObjectMapper json) {
        this.sqs = sqs;
        this.sns = sns;
        this.resources = resources;
        this.json = json;
    }

    @Override
    public void sendProcessingJob(ProcessAssetMessage message) {
        sqs.sendMessage(b -> b.queueUrl(resources.processingQueueUrl()).messageBody(toJson(message)));
    }

    @Override
    public void publishAssetPublished(AssetPublishedEvent event) {
        sns.publish(b -> b.topicArn(resources.assetPublishedTopicArn()).message(toJson(event)));
    }

    private String toJson(Object value) {
        try {
            return json.writeValueAsString(value);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Could not serialise " + value.getClass().getSimpleName(), e);
        }
    }
}
