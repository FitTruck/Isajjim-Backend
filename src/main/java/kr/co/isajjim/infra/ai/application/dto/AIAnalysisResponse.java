package kr.co.isajjim.infra.ai.application.dto;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import tools.jackson.databind.PropertyNamingStrategies;
import tools.jackson.databind.annotation.JsonNaming;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import kr.co.isajjim.domains.furniture.domain.constant.FurnitureLabel;
import kr.co.isajjim.domains.furniture.domain.constant.FurnitureType;
import lombok.Builder;
import org.springframework.util.StringUtils;

import java.util.List;

import static kr.co.isajjim.domains.estimate.application.request.EstimateRequest.MAX_IMAGES;

@JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
@Builder
public record AIAnalysisResponse(
        @Size(min = 1, max = MAX_IMAGES) List<@NotNull @Valid ImageResult> results,
        @Size(max = 4096) String error
) {
    @AssertTrue
    @JsonIgnore
    public boolean isValidOutcome() {
        return error == null ? results != null : results == null && StringUtils.hasText(error);
    }

    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public record ImageResult(
            @NotNull @Positive Long imageId,
            @NotNull @Size(max = 500) List<@NotNull @Valid FurnitureInfo> objects
    ) {}

    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    @JsonIgnoreProperties({"volume", "ply_url"})
    public record FurnitureInfo(
            @NotNull FurnitureLabel label,
            FurnitureType type,
            @PositiveOrZero @Max(1000000) Double width,
            @PositiveOrZero @Max(1000000) Double depth,
            @PositiveOrZero @Max(1000000) Double height,
            @Min(-1000000) @Max(1000000) Double centerX,
            @Min(-1000000) @Max(1000000) Double centerY
    ) {}
}
