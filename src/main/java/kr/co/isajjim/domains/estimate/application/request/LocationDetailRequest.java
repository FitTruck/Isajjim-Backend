package kr.co.isajjim.domains.estimate.application.request;

import com.fasterxml.jackson.annotation.JsonProperty;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import kr.co.isajjim.domains.estimate.domain.constant.*;

// 평수, 엘리베이터, 주차는 null이 '모름'이다. 필드가 빠진 요청은 실수로 보고 거부한다.
public record LocationDetailRequest(

        @Schema(
                description = "주소",
                example = "강원특별자치도 춘천시 강원대학길 1"
        )
        @NotBlank @Size(max = 255)
        String address,

        @Schema(
                description = "상세 주소",
                example = "다온관(남) 901호"
        )
        @Size(max = 255)
        String detailAddress,

        @Schema(
                description = "건물 종류",
                example = "APARTMENT"
        )
        @NotNull
        BuildingType buildingType,

        @Schema(
                description = "집 평수 (모르면 null, 생략 불가)",
                example = "UNDER_10",
                nullable = true
        )
        @JsonProperty(required = true)
        RoomSize roomSize,

        @Schema(
                description = "층",
                example = "FL_1"
        )
        @NotNull
        Floor floor,

        @Schema(
                description = "엘리베이터 (모르면 null, 생략 불가)",
                example = "true",
                nullable = true
        )
        @JsonProperty(required = true)
        Boolean elevator,

        @Schema(
                description = "사다리차",
                example = "REQUIRED"
        )
        @NotNull
        LadderTruck ladderTruck,

        @Schema(
                description = "방 구조",
                example = "STUDIO"
        )
        @NotNull
        RoomType roomType,

        @Schema(
                description = "복층",
                example = "false"
        )
        @NotNull
        Boolean duplex,

        @Schema(
                description = "1층 별도 계단",
                example = "false"
        )
        @NotNull
        Boolean groundStair,

        @Schema(
                description = "주차 (모르면 null, 생략 불가)",
                example = "true",
                nullable = true
        )
        @JsonProperty(required = true)
        Boolean parking
) {
}
