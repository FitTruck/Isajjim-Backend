package kr.co.isajjim.domains.user.application.request;

import com.fasterxml.jackson.annotation.JsonIgnore;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import kr.co.isajjim.domains.user.domain.constant.ServiceRegion;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.Set;

public record PartnerServiceInfoRequest(
        @Schema(description = "활동 지역(시·도)", example = "[\"SEOUL\", \"GYEONGGI\"]")
        @NotEmpty
        Set<@NotNull ServiceRegion> regions,

        @Schema(description = "보유한 1톤 트럭 수", example = "2")
        @NotNull @PositiveOrZero @Max(1000)
        Integer oneTonTruckCount,

        @Schema(description = "보유한 2.5톤 트럭 수", example = "1")
        @NotNull @PositiveOrZero @Max(1000)
        Integer twoPointFiveTonTruckCount,

        @Schema(description = "보유한 5톤 트럭 수", example = "0")
        @NotNull @PositiveOrZero @Max(1000)
        Integer fiveTonTruckCount,

        @Schema(description = "이사가 가능한 요일", example = "[\"MONDAY\", \"SATURDAY\"]")
        @NotEmpty
        Set<@NotNull DayOfWeek> availableDays,

        @Schema(description = "가능한 요일이지만 쉬는 날짜. 없으면 생략합니다.", example = "[\"2027-01-01\"]")
        @Size(max = 366)
        Set<@NotNull LocalDate> closedDates
) {
    @JsonIgnore
    @Schema(hidden = true)
    @AssertTrue(message = "트럭은 한 대 이상 등록해야 합니다.")
    public boolean isTruckRegistered() {
        return isPositive(oneTonTruckCount) || isPositive(twoPointFiveTonTruckCount) || isPositive(fiveTonTruckCount);
    }

    private static boolean isPositive(Integer count) {
        return count != null && count > 0;
    }
}
