package io.github.varshasellen.vod.it;

import java.util.Map;

import org.testcontainers.containers.localstack.LocalStackContainer;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.dynamodb.DynamoDbClient;
import software.amazon.awssdk.services.dynamodb.model.AttributeDefinition;
import software.amazon.awssdk.services.dynamodb.model.BillingMode;
import software.amazon.awssdk.services.dynamodb.model.KeySchemaElement;
import software.amazon.awssdk.services.dynamodb.model.KeyType;
import software.amazon.awssdk.services.dynamodb.model.ScalarAttributeType;
import software.amazon.awssdk.services.sns.SnsClient;
import software.amazon.awssdk.services.sqs.SqsClient;
import software.amazon.awssdk.services.sqs.model.QueueAttributeName;

/**
 * Creates in LocalStack the same resources that infra/terraform defines, with a short
 * visibility timeout so retry tests finish quickly.
 */
public final class LocalAwsResources {

    public static final String PROCESSING_QUEUE = "vod-processing";
    public static final String PROCESSING_DLQ = "vod-processing-dlq";
    public static final String CATALOG_QUEUE = "vod-catalog";
    public static final String CATALOG_DLQ = "vod-catalog-dlq";
    public static final String TOPIC = "vod-asset-published";
    public static final String TABLE = "vod-catalog";
    static final int MAX_RECEIVE_COUNT = 3;

    private LocalAwsResources() {
    }

    public static void create(LocalStackContainer localstack) {
        try (SqsClient sqs = sqs(localstack); SnsClient sns = sns(localstack); DynamoDbClient dynamo = dynamo(localstack)) {
            queueWithDlq(sqs, PROCESSING_QUEUE, PROCESSING_DLQ);
            String catalogQueueArn = queueWithDlq(sqs, CATALOG_QUEUE, CATALOG_DLQ);

            String topicArn = sns.createTopic(b -> b.name(TOPIC)).topicArn();
            sns.subscribe(b -> b
                    .topicArn(topicArn)
                    .protocol("sqs")
                    .endpoint(catalogQueueArn)
                    .attributes(Map.of("RawMessageDelivery", "true")));

            dynamo.createTable(b -> b
                    .tableName(TABLE)
                    .billingMode(BillingMode.PAY_PER_REQUEST)
                    .attributeDefinitions(AttributeDefinition.builder()
                            .attributeName("assetId").attributeType(ScalarAttributeType.S).build())
                    .keySchema(KeySchemaElement.builder()
                            .attributeName("assetId").keyType(KeyType.HASH).build()));
        }
    }

    private static String queueWithDlq(SqsClient sqs, String name, String dlqName) {
        String dlqUrl = sqs.createQueue(b -> b.queueName(dlqName)).queueUrl();
        String dlqArn = arn(sqs, dlqUrl);
        String redrivePolicy = "{\"deadLetterTargetArn\":\"" + dlqArn + "\",\"maxReceiveCount\":\"" + MAX_RECEIVE_COUNT + "\"}";
        String url = sqs.createQueue(b -> b
                .queueName(name)
                .attributes(Map.of(
                        QueueAttributeName.VISIBILITY_TIMEOUT, "5",
                        QueueAttributeName.REDRIVE_POLICY, redrivePolicy)))
                .queueUrl();
        return arn(sqs, url);
    }

    private static String arn(SqsClient sqs, String queueUrl) {
        return sqs.getQueueAttributes(b -> b.queueUrl(queueUrl).attributeNames(QueueAttributeName.QUEUE_ARN))
                .attributes().get(QueueAttributeName.QUEUE_ARN);
    }

    public static SqsClient sqs(LocalStackContainer localstack) {
        return SqsClient.builder()
                .endpointOverride(localstack.getEndpoint())
                .region(Region.of(localstack.getRegion()))
                .credentialsProvider(credentials(localstack))
                .build();
    }

    public static SnsClient sns(LocalStackContainer localstack) {
        return SnsClient.builder()
                .endpointOverride(localstack.getEndpoint())
                .region(Region.of(localstack.getRegion()))
                .credentialsProvider(credentials(localstack))
                .build();
    }

    public static DynamoDbClient dynamo(LocalStackContainer localstack) {
        return DynamoDbClient.builder()
                .endpointOverride(localstack.getEndpoint())
                .region(Region.of(localstack.getRegion()))
                .credentialsProvider(credentials(localstack))
                .build();
    }

    private static StaticCredentialsProvider credentials(LocalStackContainer localstack) {
        return StaticCredentialsProvider.create(
                AwsBasicCredentials.create(localstack.getAccessKey(), localstack.getSecretKey()));
    }
}
