package kr.co.isajjim.domains.estimate.application.usecase;

import kr.co.isajjim.domains.estimate.application.mapper.EstimateChatSummaryMapper;
import kr.co.isajjim.domains.estimate.application.mapper.EstimateMapper;
import kr.co.isajjim.domains.estimate.application.request.*;
import kr.co.isajjim.domains.estimate.application.response.*;
import kr.co.isajjim.domains.estimate.domain.service.EstimateAnalysisService;
import kr.co.isajjim.domains.estimate.domain.event.EstimateCreatedEvent;
import kr.co.isajjim.domains.estimate.domain.service.EstimateNotificationService;
import kr.co.isajjim.domains.estimate.domain.service.EstimateService;
import kr.co.isajjim.domains.estimate.persistence.entity.Estimate;
import kr.co.isajjim.domains.furniture.domain.service.FurnitureService;
import kr.co.isajjim.domains.image.application.response.ImageAnalysisDto;
import kr.co.isajjim.domains.user.domain.service.UserService;
import kr.co.isajjim.domains.user.persistence.entity.UserEntity;
import kr.co.isajjim.global.annotation.UseCase;
import kr.co.isajjim.infra.ai.application.dto.AIAnalysisResponse;
import kr.co.isajjim.infra.s3.domain.constant.S3Folder;
import kr.co.isajjim.infra.s3.domain.service.S3Service;
import lombok.RequiredArgsConstructor;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.util.List;

@UseCase
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class EstimateUseCase {

    private final FurnitureService furnitureService;
    private final EstimateService estimateService;
    private final EstimateNotificationService notificationService;
    private final ApplicationEventPublisher eventPublisher;
    private final UserService userService;
    private final EstimateAnalysisService analysis;
    private final S3Service s3Service;

    @Transactional
    public Long createAndAnalyze(EstimateRequest request, Long userId) {
        request.imageUrls().forEach(url -> s3Service.validateFileUrl(url, S3Folder.ROOM, userId));
        UserEntity user = userService.getReference(userId);
        Estimate estimate = estimateService.createEstimate(request, user);
        List<ImageAnalysisDto> imageDtos = estimate.getImages().stream()
                .map(image -> new ImageAnalysisDto(image.getId(), image.getImageUrl()))
                .toList();
        eventPublisher.publishEvent(new EstimateCreatedEvent(estimate.getId(), imageDtos));
        return estimate.getId();
    }

    public EstimateDetailListResponse getEstimates(Long userId) {
        List<Estimate> estimates = estimateService.getEstimatesByUserId(userId);
        List<EstimateDetailResponse> responses = estimates.stream().map(EstimateMapper::fromEstimate).toList();
        return EstimateMapper.toEstimateDetailListResponse(responses);
    }

    public EstimateDetailResponse getDetailEstimates(Long estimateId, Long userId) {
        Estimate estimate = estimateService.getDetail(estimateId);
        estimate.validateOwner(userId);

        return EstimateMapper.fromEstimate(estimate);
    }

    @Transactional
    public void updateDefaultInfo(Long estimateId, EstimateUpdateRequest request, Long userId) {
        Estimate estimate = estimateService.getForUpdate(estimateId);
        estimate.validateOwner(userId);

        estimateService.updateDefaultInfo(estimate, request);
    }

    @Transactional
    public void updateFurniture(Long estimateId, EstimateFurnitureUpdateRequest request, Long userId) {
        Estimate estimate = estimateService.getForUpdate(estimateId);
        estimate.validateOwner(userId);

        furnitureService.updateFurnitureQuantity(estimateId, request.furnitureId(), request.quantity());
    }

    @Transactional
    public void updateItems(Long estimateId, EstimateItemUpdateRequest request, Long userId) {
        Estimate estimate = estimateService.getForUpdate(estimateId);
        estimate.validateOwner(userId);

        estimateService.updateItems(estimate, request);
    }

    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public SseEmitter subscribe(Long estimateId, Long userId) {
        return notificationService.subscribe(estimateId, userId);
    }

    @Transactional
    public void saveFurnitureList(Long estimateId, AIAnalysisResponse request) {
        analysis.finish(estimateId, request);
    }

    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public EstimateChatSummaryResponse generateChatSummary(String chatContent) {
        String summary = estimateService.generateChatSummary(chatContent);
        return EstimateChatSummaryMapper.toEstimateChatSummaryResponse(summary);
    }
}
