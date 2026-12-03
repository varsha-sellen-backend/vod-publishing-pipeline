package io.github.varshasellen.vod.messaging;

import java.time.Duration;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.SmartLifecycle;
import software.amazon.awssdk.services.sqs.SqsClient;
import software.amazon.awssdk.services.sqs.model.Message;
import software.amazon.awssdk.services.sqs.model.MessageSystemAttributeName;

/**
 * Long-polls one SQS queue. It only parses, delegates and acknowledges:
 * <ul>
 *   <li>handler returns: delete the message</li>
 *   <li>poison message: copy it to the DLQ and delete it, so it never blocks the queue</li>
 *   <li>any other failure: leave it on the queue and set its visibility to the backoff delay;
 *       after maxReceiveCount attempts SQS moves it to the DLQ</li>
 * </ul>
 */
public class SqsQueuePoller<T> implements SmartLifecycle {

    private static final Logger log = LoggerFactory.getLogger(SqsQueuePoller.class);

    private final String name;
    private final String queueUrl;
    private final String deadLetterQueueUrl;
    private final Class<T> messageType;
    private final MessageHandler<T> handler;
    private final SqsClient sqs;
    private final ObjectMapper json;
    private final RetryPolicy retryPolicy;
    private final MessageMetrics metrics;
    private final int waitTimeSeconds;
    private final int maxMessages;

    private volatile boolean running;
    private ExecutorService executor;

    public SqsQueuePoller(String name, String queueUrl, String deadLetterQueueUrl, Class<T> messageType,
                          MessageHandler<T> handler, SqsClient sqs, ObjectMapper json, RetryPolicy retryPolicy,
                          MessageMetrics metrics, int waitTimeSeconds, int maxMessages) {
        this.name = name;
        this.queueUrl = queueUrl;
        this.deadLetterQueueUrl = deadLetterQueueUrl;
        this.messageType = messageType;
        this.handler = handler;
        this.sqs = sqs;
        this.json = json;
        this.retryPolicy = retryPolicy;
        this.metrics = metrics;
        this.waitTimeSeconds = waitTimeSeconds;
        this.maxMessages = maxMessages;
        metrics.register(name);
    }

    @Override
    public void start() {
        running = true;
        executor = Executors.newSingleThreadExecutor(r -> new Thread(r, "sqs-poller-" + name));
        executor.submit(this::pollLoop);
        log.info("Started poller {} on {}", name, queueUrl);
    }

    @Override
    public void stop() {
        running = false;
        if (executor != null) {
            executor.shutdown();
            try {
                executor.awaitTermination(waitTimeSeconds + 5L, TimeUnit.SECONDS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
    }

    @Override
    public boolean isRunning() {
        return running;
    }

    private void pollLoop() {
        while (running) {
            try {
                var response = sqs.receiveMessage(b -> b
                        .queueUrl(queueUrl)
                        .maxNumberOfMessages(maxMessages)
                        .waitTimeSeconds(waitTimeSeconds)
                        .messageSystemAttributeNames(MessageSystemAttributeName.APPROXIMATE_RECEIVE_COUNT));
                for (Message message : response.messages()) {
                    process(message);
                }
            } catch (Exception e) {
                if (!running) {
                    break;
                }
                log.warn("Poller {} failed to receive, backing off: {}", name, e.toString());
                sleep(Duration.ofSeconds(1));
            }
        }
    }

    void process(Message message) {
        int receiveCount = receiveCount(message);
        try {
            T parsed = parse(message.body());
            handler.handle(parsed);
            delete(message);
            metrics.processed(name);
        } catch (PoisonMessageException e) {
            metrics.failed(name);
            log.warn("Poller {} got a poison message {}: {}", name, message.messageId(), e.getMessage());
            sendToDeadLetterQueue(message);
        } catch (Exception e) {
            metrics.failed(name);
            Duration delay = retryPolicy.delayAfterFailure(receiveCount);
            log.warn("Poller {} attempt {} of {} failed for message {}, retry in {}: {}",
                    name, receiveCount, retryPolicy.maxAttempts(), message.messageId(), delay, e.toString());
            sqs.changeMessageVisibility(b -> b
                    .queueUrl(queueUrl)
                    .receiptHandle(message.receiptHandle())
                    .visibilityTimeout((int) delay.toSeconds()));
        }
    }

    private T parse(String body) {
        if (messageType == String.class) {
            return messageType.cast(body);
        }
        try {
            return json.readValue(body, messageType);
        } catch (Exception e) {
            throw new PoisonMessageException("Unreadable " + messageType.getSimpleName(), e);
        }
    }

    private void sendToDeadLetterQueue(Message message) {
        if (deadLetterQueueUrl != null) {
            sqs.sendMessage(b -> b.queueUrl(deadLetterQueueUrl).messageBody(message.body()));
        }
        delete(message);
    }

    private void delete(Message message) {
        sqs.deleteMessage(b -> b.queueUrl(queueUrl).receiptHandle(message.receiptHandle()));
    }

    private static int receiveCount(Message message) {
        String value = message.attributes().get(MessageSystemAttributeName.APPROXIMATE_RECEIVE_COUNT);
        return value == null ? 1 : Integer.parseInt(value);
    }

    private static void sleep(Duration duration) {
        try {
            Thread.sleep(duration);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
