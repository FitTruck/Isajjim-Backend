package kr.co.isajjim.domains.furniture.application.mapper;

import kr.co.isajjim.domains.furniture.application.dto.FurnitureResponse;
import kr.co.isajjim.domains.furniture.domain.FurnitureEvidence;
import kr.co.isajjim.domains.furniture.persistence.entity.Furniture;
import kr.co.isajjim.infra.ai.application.dto.AIAnalysisResponse;

public class FurnitureMapper {
    public static Furniture toFurniture(
            AIAnalysisResponse.FurnitureInfo info,
            FurnitureEvidence evidence
    ) {
        boolean measured = "MEASURED".equals(info.status());
        return Furniture.builder()
                .label(info.label())
                .type(info.type())
                .width(measured ? info.width() : null)
                .depth(measured ? info.depth() : null)
                .height(measured ? info.height() : null)
                .quantity(info.label().isFixedFixture() ? 0 : 1)
                .evidence(evidence)
                .centerX(info.centerX())
                .centerY(info.centerY())
                .build();
    }

    public static FurnitureResponse fromFurniture(
            Furniture furniture
    ) {
        return FurnitureResponse.builder()
                .furnitureId(furniture.getId())
                .label(furniture.getLabel())
                .type(furniture.getType())
                .quantity(furniture.getQuantity())
                .centerX(furniture.getCenterX())
                .centerY(furniture.getCenterY())
                .width(furniture.getWidth())
                .height(furniture.getHeight())
                .depth(furniture.getDepth())
                .evidence(furniture.getEvidence())
                .build();
    }
}
