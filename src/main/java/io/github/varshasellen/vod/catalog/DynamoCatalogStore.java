package io.github.varshasellen.vod.catalog;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import io.github.varshasellen.vod.catalog.CatalogEntry.CatalogRendition;
import io.github.varshasellen.vod.config.AwsResources;
import org.springframework.stereotype.Repository;
import software.amazon.awssdk.services.dynamodb.DynamoDbClient;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.ConditionalCheckFailedException;

@Repository
public class DynamoCatalogStore implements CatalogStore {

    private final DynamoDbClient dynamo;
    private final String table;

    public DynamoCatalogStore(DynamoDbClient dynamo, AwsResources resources) {
        this.dynamo = dynamo;
        this.table = resources.catalogTable();
    }

    @Override
    public boolean saveIfNewer(CatalogEntry entry) {
        try {
            // The version check runs inside DynamoDB, so it also holds with concurrent consumers.
            dynamo.putItem(b -> b
                    .tableName(table)
                    .item(toItem(entry))
                    .conditionExpression("attribute_not_exists(assetId) OR version < :version")
                    .expressionAttributeValues(Map.of(":version", number(entry.version()))));
            return true;
        } catch (ConditionalCheckFailedException e) {
            return false;
        }
    }

    @Override
    public Optional<CatalogEntry> find(UUID assetId) {
        var response = dynamo.getItem(b -> b
                .tableName(table)
                .key(Map.of("assetId", string(assetId.toString())))
                .consistentRead(true));
        return response.hasItem() && !response.item().isEmpty()
                ? Optional.of(fromItem(response.item()))
                : Optional.empty();
    }

    private static Map<String, AttributeValue> toItem(CatalogEntry entry) {
        List<AttributeValue> renditions = entry.renditions().stream()
                .map(r -> AttributeValue.fromM(Map.of(
                        "resolution", string(r.resolution()),
                        "uri", string(r.uri()))))
                .toList();
        return Map.of(
                "assetId", string(entry.assetId().toString()),
                "title", string(entry.title()),
                "version", number(entry.version()),
                "renditions", AttributeValue.fromL(renditions),
                "publishedAt", string(entry.publishedAt().toString()));
    }

    private static CatalogEntry fromItem(Map<String, AttributeValue> item) {
        List<CatalogRendition> renditions = item.get("renditions").l().stream()
                .map(v -> new CatalogRendition(v.m().get("resolution").s(), v.m().get("uri").s()))
                .toList();
        return new CatalogEntry(
                UUID.fromString(item.get("assetId").s()),
                item.get("title").s(),
                Long.parseLong(item.get("version").n()),
                renditions,
                Instant.parse(item.get("publishedAt").s()));
    }

    private static AttributeValue string(String value) {
        return AttributeValue.fromS(value);
    }

    private static AttributeValue number(long value) {
        return AttributeValue.fromN(Long.toString(value));
    }
}
