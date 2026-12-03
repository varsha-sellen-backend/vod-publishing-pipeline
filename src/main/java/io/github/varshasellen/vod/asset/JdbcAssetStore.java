package io.github.varshasellen.vod.asset;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
public class JdbcAssetStore implements AssetStore {

    private final JdbcClient jdbc;

    public JdbcAssetStore(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public void insert(Asset asset) {
        jdbc.sql("""
                insert into assets (id, title, source_uri, status, version, created_at, updated_at)
                values (:id, :title, :sourceUri, :status, :version, :createdAt, :updatedAt)
                """)
                .param("id", asset.id())
                .param("title", asset.title())
                .param("sourceUri", asset.sourceUri())
                .param("status", asset.status().name())
                .param("version", asset.version())
                .param("createdAt", toDb(asset.createdAt()))
                .param("updatedAt", toDb(asset.updatedAt()))
                .update();
    }

    @Override
    public Optional<Asset> find(UUID id) {
        return jdbc.sql("""
                select id, title, source_uri, status, version, created_at, updated_at
                from assets where id = :id
                """)
                .param("id", id)
                .query(JdbcAssetStore::mapAsset)
                .optional();
    }

    @Override
    public List<Rendition> renditionsOf(UUID assetId) {
        return jdbc.sql("""
                select id, asset_id, resolution, width, height, bitrate_kbps, uri, created_at
                from renditions where asset_id = :assetId order by height
                """)
                .param("assetId", assetId)
                .query(JdbcAssetStore::mapRendition)
                .list();
    }

    @Override
    public boolean transition(UUID id, AssetStatus from, AssetStatus to, Instant at) {
        if (!from.canMoveTo(to)) {
            throw new IllegalStateException("Transition " + from + " -> " + to + " is not allowed");
        }
        // Conditional update: two workers racing on the same asset cannot both win.
        int updated = jdbc.sql("""
                update assets set status = :to, version = version + 1, updated_at = :at
                where id = :id and status = :from
                """)
                .param("to", to.name())
                .param("at", toDb(at))
                .param("id", id)
                .param("from", from.name())
                .update();
        return updated == 1;
    }

    @Override
    @Transactional
    public boolean publish(UUID id, List<Rendition> renditions, Instant at) {
        for (Rendition r : renditions) {
            jdbc.sql("""
                    insert into renditions (id, asset_id, resolution, width, height, bitrate_kbps, uri, created_at)
                    values (:id, :assetId, :resolution, :width, :height, :bitrateKbps, :uri, :createdAt)
                    on conflict (asset_id, resolution) do nothing
                    """)
                    .param("id", r.id())
                    .param("assetId", r.assetId())
                    .param("resolution", r.resolution())
                    .param("width", r.width())
                    .param("height", r.height())
                    .param("bitrateKbps", r.bitrateKbps())
                    .param("uri", r.uri())
                    .param("createdAt", toDb(r.createdAt()))
                    .update();
        }
        return transition(id, AssetStatus.PROCESSING, AssetStatus.PUBLISHED, at);
    }

    private static Asset mapAsset(ResultSet rs, int rowNum) throws SQLException {
        return new Asset(
                rs.getObject("id", UUID.class),
                rs.getString("title"),
                rs.getString("source_uri"),
                AssetStatus.valueOf(rs.getString("status")),
                rs.getLong("version"),
                fromDb(rs, "created_at"),
                fromDb(rs, "updated_at"));
    }

    private static Rendition mapRendition(ResultSet rs, int rowNum) throws SQLException {
        return new Rendition(
                rs.getObject("id", UUID.class),
                rs.getObject("asset_id", UUID.class),
                rs.getString("resolution"),
                rs.getInt("width"),
                rs.getInt("height"),
                rs.getInt("bitrate_kbps"),
                rs.getString("uri"),
                fromDb(rs, "created_at"));
    }

    private static OffsetDateTime toDb(Instant instant) {
        return instant.atOffset(ZoneOffset.UTC);
    }

    private static Instant fromDb(ResultSet rs, String column) throws SQLException {
        return rs.getObject(column, OffsetDateTime.class).toInstant();
    }
}
