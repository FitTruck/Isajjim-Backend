package kr.co.isajjim.infra.ai.application.dto;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import tools.jackson.databind.PropertyNamingStrategies;
import tools.jackson.databind.annotation.JsonNaming;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import kr.co.isajjim.domains.furniture.domain.FurnitureEvidence;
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
            @Min(-1000000) @Max(1000000) Double centerY,
            @Pattern(regexp = "[a-zA-Z0-9:_-]{1,64}") String objectId,
            @DecimalMin("0") @DecimalMax("1") Double confidence,
            @Size(min = 4, max = 4) List<@NotNull @Min(-1000000) @Max(1000000) Double> bboxXyxy,
            @Pattern(regexp = "ORIGINAL|DUPLICATE|OVERLAP") String matchMethod,
            @Pattern(regexp = "MEASURED|UNMEASURED|ESTIMATED") String measurementStatus,
            @Valid FurnitureEvidence.Clothing clothing
    ) {
        // Legacy clients send only these seven fields. Never group them by label.
        public FurnitureInfo(FurnitureLabel label, FurnitureType type, Double width, Double depth,
                             Double height, Double centerX, Double centerY) {
            this(label, type, width, depth, height, centerX, centerY, null, null, null, null, null, null);
        }

        public String status() {
            if (clothing != null) return "ESTIMATED";
            if (width == null || depth == null || height == null || width <= 0 || depth <= 0 || height <= 0) {
                return "UNMEASURED";
            }
            return "MEASURED";
        }

        @AssertTrue
        @JsonIgnore
        public boolean isConsistent() {
            if (measurementStatus != null && !measurementStatus.equals(status())) return false;
            if (clothing != null && (label != FurnitureLabel.CLOTHING || width != null
                    || height != null || depth != null)) return false;
            if (label == FurnitureLabel.CLOTHING && "MEASURED".equals(status())) return false;
            if ((matchMethod == null) != (objectId == null)) return false;
            return bboxXyxy == null || (bboxXyxy.size() == 4 && bboxXyxy.stream().noneMatch(java.util.Objects::isNull)
                    && bboxXyxy.get(0) < bboxXyxy.get(2) && bboxXyxy.get(1) < bboxXyxy.get(3));
        }
    }
}
