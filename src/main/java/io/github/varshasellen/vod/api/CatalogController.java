package io.github.varshasellen.vod.api;

import java.util.UUID;

import io.github.varshasellen.vod.asset.AssetNotFoundException;
import io.github.varshasellen.vod.catalog.CatalogEntry;
import io.github.varshasellen.vod.catalog.CatalogStore;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Read side: served from DynamoDB only, never from PostgreSQL. */
@RestController
@RequestMapping("/catalog")
public class CatalogController {

    private final CatalogStore catalog;

    public CatalogController(CatalogStore catalog) {
        this.catalog = catalog;
    }

    @GetMapping("/{id}")
    public CatalogEntry get(@PathVariable UUID id) {
        return catalog.find(id).orElseThrow(() -> new AssetNotFoundException(id));
    }
}
