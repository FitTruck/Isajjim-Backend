package kr.co.isajjim.domains.estimate.application.request;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;

import java.util.List;

public record EstimateRequest(

        @Schema(
                description = "이미지 URL 목록",
                example = "[\"https://bucket.s3.ap-northeast-2.amazonaws.com/room/1/00000000-0000-0000-0000-000000000001.jpg\"]"
        )
        @NotEmpty
        @Size(max = MAX_IMAGES)
        List<@NotBlank @Size(max = 255) String> imageUrls
) {
    public static final int MAX_IMAGES = 20;
}
