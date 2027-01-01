package kr.co.isajjim.domains.user.application.response;

import io.swagger.v3.oas.annotations.media.Schema;
import kr.co.isajjim.domains.user.domain.constant.ServiceRegion;
import lombok.Builder;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.List;

@Builder
public record PartnerServiceInfoResponse(
        @Schema(description = "활동 지역(시·도)", example = "[\"SEOUL\", \"GYEONGGI\"]")
        List<ServiceRegion> regions,

        @Schema(description = "보유한 1톤 트럭 수", example = "2")
        Integer oneTonTruckCount,

        @Schema(description = "보유한 2.5톤 트럭 수", example = "1")
        Integer twoPointFiveTonTruckCount,

        @Schema(description = "보유한 5톤 트럭 수", example = "0")
        Integer fiveTonTruckCount,

        @Schema(description = "이전 앱이 보낸 요일. 업체를 고를 때 쓰지 않습니다.", deprecated = true)
        List<DayOfWeek> availableDays,

        @Schema(description = "이전 앱이 보낸 쉬는 날. 업체를 고를 때 쓰지 않습니다.", deprecated = true)
        List<LocalDate> closedDates
) {
}
