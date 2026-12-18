package kr.co.isajjim.domains.furniture.domain.service;

import kr.co.isajjim.domains.furniture.application.mapper.FurnitureMapper;
import kr.co.isajjim.domains.furniture.domain.constant.FurnitureLabel;
import kr.co.isajjim.domains.furniture.domain.constant.FurnitureType;
import kr.co.isajjim.domains.furniture.persistence.entity.Furniture;
import kr.co.isajjim.domains.furniture.persistence.repository.FurnitureRepository;
import kr.co.isajjim.domains.image.domain.service.ImageService;
import kr.co.isajjim.domains.image.persistence.entity.Image;
import kr.co.isajjim.global.common.ResponseCode;
import kr.co.isajjim.global.exception.BaseException;
import kr.co.isajjim.infra.ai.application.dto.AIAnalysisResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class FurnitureService {

    private final FurnitureRepository furnitureRepository;
    private final ImageService imageService;

    @Transactional
    public void saveFurnitureList(Long estimateId, List<AIAnalysisResponse.ImageResult> results) {
        List<Image> images = imageService.getAllByEstimateId(estimateId);
        if (results == null || results.isEmpty() || images.size() != results.size()) {
            throw new BaseException(ResponseCode.INVALID_METHOD_ARGUMENT);
        }

        Map<Long, AIAnalysisResponse.ImageResult> byImage = new HashMap<>();
        for (var result : results) {
            if (byImage.put(result.imageId(), result) != null) {
                throw new BaseException(ResponseCode.INVALID_METHOD_ARGUMENT);
            }
        }
        // AI가 보낸 ID로 임의 사진을 조회하지 않고, 이 견적에 속한 사진만 갱신한다.
        for (Image image : images) {
            var result = byImage.get(image.getId());
            if (result == null) {
                throw new BaseException(ResponseCode.INVALID_FURNITURE_ESTIMATE_ASSOCIATION);
            }
            addGroupedFurniture(image, result.objects());
        }
    }

    public void updateFurnitureQuantity(Long estimateId, Long furnitureId, Integer quantity) {
        Furniture furniture = furnitureRepository.findById(furnitureId)
                .orElseThrow(() -> new BaseException(ResponseCode.NOT_FOUND_FURNITURE));
        furniture.validateBelongsTo(estimateId);
        furniture.updateQuantity(quantity);
    }

    private record Group(FurnitureLabel label, FurnitureType type) {}

    private void addGroupedFurniture(Image image, List<AIAnalysisResponse.FurnitureInfo> objects) {
        Map<Group, Furniture> grouped = new HashMap<>();
        for (var info : objects) {
            Group key = new Group(info.label(), info.type());
            Furniture current = grouped.get(key);
            if (current == null) {
                grouped.put(key, FurnitureMapper.toFurniture(1, info));
            } else {
                current.updateQuantity(current.getQuantity() + 1);
            }
        }
        // 관리 중인 Image에 연결하면 커밋 시 cascade로 각 그룹이 한 번만 저장된다.
        grouped.values().stream()
                .sorted(Comparator.comparing(f -> f.getLabel().name()))
                .forEach(image::addFurniture);
    }
}
