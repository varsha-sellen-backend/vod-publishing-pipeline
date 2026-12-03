package io.github.varshasellen.vod.config;

/** Queue URLs, topic ARN and table name, resolved once at startup from the configured names. */
public record AwsResources(
        String processingQueueUrl,
        String processingDlqUrl,
        String catalogQueueUrl,
        String catalogDlqUrl,
        String assetPublishedTopicArn,
        String catalogTable) {
}
