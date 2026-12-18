package kr.co.isajjim.domains.estimate.application.request;

import com.fasterxml.jackson.annotation.JsonIgnore;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import kr.co.isajjim.domains.estimate.persistence.entity.ItemCategory;
import kr.co.isajjim.domains.estimate.persistence.entity.ItemType;
import lombok.Builder;

import java.util.List;

@Builder
public record EstimateItemUpdateRequest(
        @Schema(description = "견적 목록")
        @NotNull @Size(max = 100)
        List<@NotNull @Valid ItemDetail> items
) {
    public record ItemDetail(
            @NotNull ItemCategory category,
            @NotNull ItemType type,
            @Schema(example = "1")
            @NotNull @Min(0) @Max(10000) Integer quantity
    ) {
        @JsonIgnore
        @AssertTrue(message = "항목 분류와 종류가 일치해야 합니다.")
        public boolean isMatchingCategory() {
            return type == null || type.getCategory() == category;
        }
    }
}
