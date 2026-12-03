package io.github.varshasellen.vod.api;

import java.net.URI;
import java.util.UUID;

import io.github.varshasellen.vod.asset.AssetService;
import io.github.varshasellen.vod.asset.AssetView;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

@RestController
@RequestMapping("/assets")
public class AssetController {

    private final AssetService assets;

    public AssetController(AssetService assets) {
        this.assets = assets;
    }

    /** 202: the asset is stored, processing happens asynchronously. */
    @PostMapping
    public ResponseEntity<AssetView> register(@Valid @RequestBody RegisterAssetRequest request) {
        AssetView asset = assets.register(request.title(), request.sourceUri());
        URI location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{id}")
                .buildAndExpand(asset.id())
                .toUri();
        return ResponseEntity.accepted().location(location).body(asset);
    }

    @GetMapping("/{id}")
    public AssetView get(@PathVariable UUID id) {
        return assets.get(id);
    }
}
