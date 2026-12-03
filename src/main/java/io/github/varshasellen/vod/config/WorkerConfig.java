package io.github.varshasellen.vod.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.varshasellen.vod.catalog.CatalogDeadLetterHandler;
import io.github.varshasellen.vod.catalog.CatalogEventHandler;
import io.github.varshasellen.vod.messaging.AssetPublishedEvent;
import io.github.varshasellen.vod.messaging.MessageHandler;
import io.github.varshasellen.vod.messaging.MessageMetrics;
import io.github.varshasellen.vod.messaging.ProcessAssetMessage;
import io.github.varshasellen.vod.messaging.RetryPolicy;
import io.github.varshasellen.vod.messaging.SqsQueuePoller;
import io.github.varshasellen.vod.worker.ProcessAssetHandler;
import io.github.varshasellen.vod.worker.ProcessingDeadLetterHandler;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import software.amazon.awssdk.services.sqs.SqsClient;

/** One poller per queue. Set vod.worker.enabled=false to run the API alone. */
@Configuration(proxyBeanMethods = false)
@ConditionalOnProperty(prefix = "vod.worker", name = "enabled", havingValue = "true", matchIfMissing = true)
public class WorkerConfig {

    @Bean
    RetryPolicy retryPolicy(VodProperties properties) {
        return new RetryPolicy(properties.worker().maxAttempts(), properties.worker().backoff());
    }

    @Bean
    SqsQueuePoller<ProcessAssetMessage> processingPoller(ProcessAssetHandler handler, Deps deps) {
        return deps.poller("processing", deps.resources.processingQueueUrl(), deps.resources.processingDlqUrl(),
                ProcessAssetMessage.class, handler::handle);
    }

    @Bean
    SqsQueuePoller<String> processingDlqPoller(ProcessingDeadLetterHandler handler, Deps deps) {
        return deps.poller("processing-dlq", deps.resources.processingDlqUrl(), null, String.class, handler::handle);
    }

    @Bean
    SqsQueuePoller<AssetPublishedEvent> catalogPoller(CatalogEventHandler handler, Deps deps) {
        return deps.poller("catalog", deps.resources.catalogQueueUrl(), deps.resources.catalogDlqUrl(),
                AssetPublishedEvent.class, handler::handle);
    }

    @Bean
    SqsQueuePoller<String> catalogDlqPoller(CatalogDeadLetterHandler handler, Deps deps) {
        return deps.poller("catalog-dlq", deps.resources.catalogDlqUrl(), null, String.class, handler::handle);
    }

    @Bean
    Deps pollerDeps(SqsClient sqs, ObjectMapper json, RetryPolicy retryPolicy, MessageMetrics metrics,
                    AwsResources resources, VodProperties properties) {
        return new Deps(sqs, json, retryPolicy, metrics, resources, properties.worker());
    }

    /** Shared collaborators, so each poller bean stays one line. */
    record Deps(SqsClient sqs, ObjectMapper json, RetryPolicy retryPolicy, MessageMetrics metrics,
                AwsResources resources, VodProperties.Worker worker) {

        <T> SqsQueuePoller<T> poller(String name, String queueUrl, String dlqUrl, Class<T> type,
                                     MessageHandler<T> handler) {
            return new SqsQueuePoller<>(name, queueUrl, dlqUrl, type, handler, sqs, json, retryPolicy, metrics,
                    worker.waitTimeSeconds(), worker.maxMessages());
        }
    }
}
