package kr.co.isajjim.domains.user.application.request;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import kr.co.isajjim.domains.user.domain.constant.MovingScale;

import java.util.Set;

public record MovingScalesRequest(
        @Schema(description = "진행 가능한 이사 규모. 보낸 값으로 전체를 교체합니다.", example = "[\"SMALL\"]")
        @NotEmpty
        Set<@NotNull MovingScale> movingScales
) {
}
