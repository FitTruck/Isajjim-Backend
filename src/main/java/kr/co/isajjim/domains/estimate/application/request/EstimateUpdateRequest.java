package kr.co.isajjim.domains.estimate.application.request;

import jakarta.validation.Valid;

import java.time.LocalDate;

public record EstimateUpdateRequest(
        LocalDate date,
        @Valid LocationDetailRequest startLocation,
        @Valid LocationDetailRequest endLocation
) {
}
