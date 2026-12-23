package kr.co.isajjim.domains.furniture.application.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import io.swagger.v3.oas.annotations.media.Schema;
import kr.co.isajjim.domains.furniture.domain.FurnitureEvidence;
import kr.co.isajjim.domains.furniture.domain.constant.FurnitureLabel;
import kr.co.isajjim.domains.furniture.domain.constant.FurnitureType;
import lombok.Builder;

@Builder
public record FurnitureResponse(

        @Schema(description = "가구 ID", example = "1")
        Long furnitureId,

        @Schema(description = "가구 종류", example = "BED")
        FurnitureLabel label,

        @Schema(description = "가구 상세(Nullable)", example = "퀸사이즈")
        FurnitureType type,

        @Schema(description = "개수", example = "1")
        Integer quantity,

        @Schema(description = "이미지 내 가구 X 위치", example = "43.2")
        Double centerX,

        @Schema(description = "이미지 내 가구 Y 위치", example = "234.2")
        Double centerY,

        @Schema(description = "width", example = "22.1")
        Double width,

        @Schema(description = "height", example = "22.1")
        Double height,

        @Schema(description = "depth", example = "22.1")
        Double depth,

        @Schema(description = "같은 실물의 사진별 관측. 첫 관측이 대표값이며 이전 견적은 null일 수 있음")
        FurnitureEvidence evidence

) {
    @JsonProperty("fixedFixture")
    @Schema(description = "기본 제외 대상인 고정 시설물인지 여부. 운반 수량은 quantity를 따른다.")
    public boolean fixedFixture() {
        return label != null && label.isFixedFixture();
    }
}
