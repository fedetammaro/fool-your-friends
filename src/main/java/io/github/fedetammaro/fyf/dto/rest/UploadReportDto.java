package io.github.fedetammaro.fyf.dto.rest;

import java.util.List;

/** Outcome of a question file upload: added, duplicates skipped, invalid lines. */
public record UploadReportDto(int added, int duplicates, List<Integer> invalidLines) {
}
