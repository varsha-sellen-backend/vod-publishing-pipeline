package io.github.varshasellen.vod.asset;

import java.time.Instant;
import java.time.ZoneOffset;
import java.util.UUID;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
public class JdbcProcessedMessageStore implements ProcessedMessageStore {

    private final JdbcClient jdbc;

    public JdbcProcessedMessageStore(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public boolean isProcessed(UUID messageId) {
        return jdbc.sql("select count(*) from processed_messages where message_id = :id")
                .param("id", messageId)
                .query(Long.class)
                .single() > 0;
    }

    @Override
    public void markProcessed(UUID messageId, UUID assetId, Instant at) {
        jdbc.sql("""
                insert into processed_messages (message_id, asset_id, processed_at)
                values (:messageId, :assetId, :at)
                on conflict (message_id) do nothing
                """)
                .param("messageId", messageId)
                .param("assetId", assetId)
                .param("at", at.atOffset(ZoneOffset.UTC))
                .update();
    }
}
