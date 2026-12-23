package kr.co.isajjim.domains.user.domain.constant;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

@Getter
@RequiredArgsConstructor
public enum MovingScale {
    SMALL("소형 이사"),
    FAMILY("가정 이사");

    private final String description;
}
