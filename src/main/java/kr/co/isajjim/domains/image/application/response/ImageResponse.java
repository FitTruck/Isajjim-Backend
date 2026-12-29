package kr.co.isajjim.domains.image.application.response;

import io.swagger.v3.oas.annotations.media.Schema;
import kr.co.isajjim.domains.furniture.application.dto.FurnitureResponse;
import lombok.Builder;

import java.util.List;

@Builder
public record ImageResponse(

        @Schema(description = "이미지 ID", example = "1")
        Long imageId,

        @Schema(description = "잠시 동안만 열리는 이미지 URL. 조회할 때마다 새로 발급하므로 저장하지 않고, 만료되면 다시 조회한다.",
                example = "https://bucket.s3.ap-northeast-2.amazonaws.com/room/1/image.jpg?X-Amz-Expires=600&X-Amz-Signature=...")
        String imageUrl,

        List<FurnitureResponse> furnitureList
) {
}
