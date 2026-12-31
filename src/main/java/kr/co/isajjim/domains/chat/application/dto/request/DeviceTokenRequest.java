package kr.co.isajjim.domains.chat.application.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import kr.co.isajjim.domains.chat.domain.constant.DeviceType;

public record DeviceTokenRequest(
        @NotBlank @Size(max = 255) String token,
        @NotNull DeviceType deviceType,
        @Schema(description = "채팅 알림을 받을지 여부 (생략 시 true)") Boolean chatEnabled,
        @Schema(description = "새로운 견적 알림을 받을지 여부 (생략 시 true)") Boolean offerEnabled,
        @Schema(description = "견적 요청 현황 알림을 받을지 여부 (생략 시 true)") Boolean estimateEnabled
) {

    public DeviceTokenRequest {
        chatEnabled = !Boolean.FALSE.equals(chatEnabled);
        offerEnabled = !Boolean.FALSE.equals(offerEnabled);
        estimateEnabled = !Boolean.FALSE.equals(estimateEnabled);
    }
}
