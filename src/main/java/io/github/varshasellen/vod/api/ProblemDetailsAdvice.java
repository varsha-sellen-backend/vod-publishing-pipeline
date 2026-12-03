package io.github.varshasellen.vod.api;

import java.net.URI;

import io.github.varshasellen.vod.asset.AssetNotFoundException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

/** RFC 7807 bodies (application/problem+json) for domain errors and validation errors. */
@RestControllerAdvice
public class ProblemDetailsAdvice extends ResponseEntityExceptionHandler {

    @ExceptionHandler(AssetNotFoundException.class)
    ProblemDetail assetNotFound(AssetNotFoundException e) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, e.getMessage());
        problem.setType(URI.create("https://github.com/varsha-sellen-backend/vod-publishing-pipeline/problems/asset-not-found"));
        problem.setTitle("Asset not found");
        problem.setProperty("assetId", e.assetId());
        return problem;
    }
}
