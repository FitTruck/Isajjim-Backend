package kr.co.isajjim.domains.image.application.mapper;

import kr.co.isajjim.domains.furniture.application.dto.FurnitureResponse;
import kr.co.isajjim.domains.furniture.application.mapper.FurnitureMapper;
import kr.co.isajjim.domains.furniture.persistence.entity.Furniture;
import kr.co.isajjim.domains.image.application.response.ImageResponse;
import kr.co.isajjim.domains.image.persistence.entity.Image;

import java.util.List;
import java.util.function.UnaryOperator;

public class ImageMapper {
    public static Image toImage(
            String imageUrl
    ) {
        return Image.builder()
                .imageUrl(imageUrl)
                .build();
    }

    /** readUrl은 저장된 주소를 응답에 넣을 서명 주소로 바꾼다. */
    public static ImageResponse fromImage(Image image, UnaryOperator<String> readUrl) {
        List<Furniture> furnitureList = image.getFurnitures();
        List<FurnitureResponse> responses = furnitureList.stream().map(FurnitureMapper::fromFurniture).toList();

        return ImageResponse.builder()
                .imageId(image.getId())
                .imageUrl(readUrl.apply(image.getImageUrl()))
                .furnitureList(responses)
                .build();
    }
}
