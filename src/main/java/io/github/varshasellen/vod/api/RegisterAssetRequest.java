package io.github.varshasellen.vod.api;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record RegisterAssetRequest(
        @NotBlank @Size(max = 300) String title,
        @NotBlank @Size(max = 2048) String sourceUri) {
}
