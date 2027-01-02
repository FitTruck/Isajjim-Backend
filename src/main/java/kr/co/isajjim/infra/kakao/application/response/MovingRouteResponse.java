package kr.co.isajjim.infra.kakao.application.response;

import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;

public record MovingRouteResponse(
        @Schema(description = "자동차 주행 거리(m)") int distance,
        @Schema(description = "예상 주행 시간(초)") int duration,
        @Schema(description = "경도, 위도 순의 WGS84 좌표열") List<double[]> points
) {}
