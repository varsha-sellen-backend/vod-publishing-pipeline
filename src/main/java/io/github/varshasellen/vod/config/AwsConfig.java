package io.github.varshasellen.vod.config;

import io.github.varshasellen.vod.config.VodProperties.Aws;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.AwsCredentialsProvider;
import software.amazon.awssdk.auth.credentials.DefaultCredentialsProvider;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.awscore.client.builder.AwsClientBuilder;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.dynamodb.DynamoDbClient;
import software.amazon.awssdk.services.sns.SnsClient;
import software.amazon.awssdk.services.sns.model.Topic;
import software.amazon.awssdk.services.sqs.SqsClient;

@Configuration(proxyBeanMethods = false)
public class AwsConfig {

    @Bean
    SqsClient sqsClient(VodProperties properties) {
        return configure(SqsClient.builder(), properties.aws()).build();
    }

    @Bean
    SnsClient snsClient(VodProperties properties) {
        return configure(SnsClient.builder(), properties.aws()).build();
    }

    @Bean
    DynamoDbClient dynamoDbClient(VodProperties properties) {
        return configure(DynamoDbClient.builder(), properties.aws()).build();
    }

    /** Fails fast at startup if a queue or the topic does not exist. */
    @Bean
    AwsResources awsResources(VodProperties properties, SqsClient sqs, SnsClient sns) {
        var names = properties.resources();
        String topicArn = sns.listTopicsPaginator().topics().stream()
                .map(Topic::topicArn)
                .filter(arn -> arn.endsWith(":" + names.assetPublishedTopic()))
                .findFirst()
                .orElseThrow(() -> new IllegalStateException("SNS topic not found: " + names.assetPublishedTopic()));
        return new AwsResources(
                queueUrl(sqs, names.processingQueue()),
                queueUrl(sqs, names.processingDlq()),
                queueUrl(sqs, names.catalogQueue()),
                queueUrl(sqs, names.catalogDlq()),
                topicArn,
                names.catalogTable());
    }

    private static String queueUrl(SqsClient sqs, String name) {
        return sqs.getQueueUrl(b -> b.queueName(name)).queueUrl();
    }

    private static <B extends AwsClientBuilder<B, ?>> B configure(B builder, Aws aws) {
        builder.region(Region.of(aws.region())).credentialsProvider(credentials(aws));
        if (aws.endpoint() != null) {
            builder.endpointOverride(aws.endpoint());
        }
        return builder;
    }

    private static AwsCredentialsProvider credentials(Aws aws) {
        if (aws.accessKey() != null && aws.secretKey() != null) {
            return StaticCredentialsProvider.create(AwsBasicCredentials.create(aws.accessKey(), aws.secretKey()));
        }
        return DefaultCredentialsProvider.create();
    }
}
