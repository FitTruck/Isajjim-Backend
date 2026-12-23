package kr.co.isajjim.domains.furniture.domain.service;

import kr.co.isajjim.domains.furniture.application.mapper.FurnitureMapper;
import kr.co.isajjim.domains.furniture.domain.FurnitureEvidence;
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

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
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
        // 물건 키는 이 콜백 안에서만 유효하다. 다른 견적이나 사진의 DB 키로 사용하지 않는다.
        Map<String, List<Hit>> tracks = new LinkedHashMap<>();
        for (Image image : images) {
            var result = byImage.get(image.getId());
            if (result == null) {
                throw new BaseException(ResponseCode.INVALID_FURNITURE_ESTIMATE_ASSOCIATION);
            }
            int index = 0;
            for (var info : result.objects()) {
                String key = info.objectId() == null ? "#" + image.getId() + ":" + index : info.objectId();
                List<Hit> hits = tracks.computeIfAbsent(key, ignored -> new ArrayList<>());
                if (!info.isConsistent() || hits.stream().anyMatch(hit -> hit.image() == image
                        || hit.info().label().matchKind() != info.label().matchKind()
                        || hit.info().type() != info.type())) {
                    throw new BaseException(ResponseCode.INVALID_METHOD_ARGUMENT);
                }
                hits.add(new Hit(image, info));
                index++;
            }
        }
        tracks.values().forEach(this::saveItem);
    }

    public void updateFurnitureQuantity(Long estimateId, Long furnitureId, Integer quantity) {
        Furniture furniture = furnitureRepository.findById(furnitureId)
                .orElseThrow(() -> new BaseException(ResponseCode.NOT_FOUND_FURNITURE));
        furniture.validateBelongsTo(estimateId);
        furniture.updateQuantity(quantity);
    }

    private record Hit(Image image, AIAnalysisResponse.FurnitureInfo info) {
        FurnitureEvidence.Observation snapshot() {
            return new FurnitureEvidence.Observation(image.getId(), info.centerX(), info.centerY(),
                    info.bboxXyxy(), info.confidence(), info.width(), info.depth(), info.height(),
                    info.status(), info.matchMethod(), info.clothing(), info.label());
        }
    }

    private void saveItem(List<Hit> views) {
        if (views.get(0).info().objectId() != null
                && views.stream().filter(hit -> "ORIGINAL".equals(hit.info().matchMethod())).count() != 1) {
            throw new BaseException(ResponseCode.INVALID_METHOD_ARGUMENT);
        }
        // A copied frame has the same label. Only a separately detected view can differ.
        for (Hit copy : views) {
            if ("DUPLICATE".equals(copy.info().matchMethod()) && views.stream().noneMatch(view ->
                    !"DUPLICATE".equals(view.info().matchMethod())
                            && view.info().label() == copy.info().label())) {
                throw new BaseException(ResponseCode.INVALID_METHOD_ARGUMENT);
            }
        }
        // 한 개의 수량과 운반 치수만 사용하고, 다른 사진의 위치와 측정 실패도 보존한다.
        views.sort(Comparator.comparing((Hit hit) -> "UNMEASURED".equals(hit.info().status()))
                .thenComparing(hit -> hit.info().confidence(), Comparator.nullsLast(Comparator.reverseOrder()))
                .thenComparing(hit -> hit.image().getId()));
        Hit best = views.get(0);
        var evidence = new FurnitureEvidence(best.info().objectId(), views.stream().map(Hit::snapshot).toList());
        best.image().addFurniture(FurnitureMapper.toFurniture(best.info(), evidence));
    }
}
