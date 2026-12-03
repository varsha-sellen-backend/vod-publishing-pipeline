package io.github.varshasellen.vod.messaging;

/**
 * A message that can never succeed (unparseable, missing fields, unknown asset).
 * The poller sends it straight to the DLQ instead of retrying it.
 */
public class PoisonMessageException extends RuntimeException {

    public PoisonMessageException(String message) {
        super(message);
    }

    public PoisonMessageException(String message, Throwable cause) {
        super(message, cause);
    }
}
