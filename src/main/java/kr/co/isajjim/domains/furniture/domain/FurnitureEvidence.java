package kr.co.isajjim.domains.furniture.domain;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import kr.co.isajjim.domains.furniture.domain.constant.FurnitureLabel;

import java.util.List;

/** One editable physical item. The first observation supplies its measurement and position. */
public record FurnitureEvidence(String objectId, List<Observation> observations) {
    public FurnitureEvidence {
        observations = List.copyOf(observations);
    }

    public record Observation(
            Long imageId, Double centerX, Double centerY, List<Double> bboxXyxy, Double confidence,
            Double width, Double depth, Double height, String measurementStatus, String matchMethod,
            Clothing clothing, FurnitureLabel detectedLabel
    ) {
        public Observation {
            if (bboxXyxy != null) bboxXyxy = List.copyOf(bboxXyxy);
        }
    }

    /** Expected packed amounts for each tested inner shape, not measurements in litres. */
    public record Clothing(
            @NotNull @Pattern(regexp = "[a-zA-Z0-9._-]{1,64}") String model,
            @NotNull @DecimalMin("0.000001") @DecimalMax("100") Double dan5,
            @DecimalMin("0.000001") @DecimalMax("100") Double post5
    ) {}
}
