package io.github.varshasellen.vod.it;

import io.github.varshasellen.vod.messaging.AwsMessagePublisher;
import io.github.varshasellen.vod.support.FaultInjectingTranscoder;
import io.github.varshasellen.vod.support.RecordingMessagePublisher;
import io.github.varshasellen.vod.transcode.MockTranscoder;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;

/**
 * Wraps the real beans: the publisher still sends to LocalStack but also records,
 * and the transcoder can be made to fail through the source URI.
 */
@TestConfiguration(proxyBeanMethods = false)
class TestDoubles {

    @Bean
    @Primary
    RecordingMessagePublisher recordingMessagePublisher(AwsMessagePublisher awsPublisher) {
        return new RecordingMessagePublisher(awsPublisher);
    }

    @Bean
    @Primary
    FaultInjectingTranscoder faultInjectingTranscoder(MockTranscoder mockTranscoder) {
        return new FaultInjectingTranscoder(mockTranscoder);
    }
}
