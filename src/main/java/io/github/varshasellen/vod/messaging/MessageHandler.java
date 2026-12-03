package io.github.varshasellen.vod.messaging;

/**
 * Business handling of one parsed message. Returning normally means the message is done
 * and may be deleted. Throwing means retry, unless it is a {@link PoisonMessageException}.
 */
@FunctionalInterface
public interface MessageHandler<T> {

    void handle(T message) throws Exception;
}
