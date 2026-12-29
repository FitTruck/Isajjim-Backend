package kr.co.isajjim.domains.estimate.domain.service;

import kr.co.isajjim.domains.estimate.application.mapper.EstimateItemMapper;
import kr.co.isajjim.domains.estimate.application.mapper.EstimateMapper;
import kr.co.isajjim.domains.estimate.application.request.EstimateItemUpdateRequest;
import kr.co.isajjim.domains.estimate.application.request.EstimateRequest;
import kr.co.isajjim.domains.estimate.application.request.EstimateUpdateRequest;
import kr.co.isajjim.domains.estimate.application.response.AdminEstimateResponse;
import kr.co.isajjim.domains.estimate.application.response.EstimateDetailResponse;
import kr.co.isajjim.domains.estimate.application.response.EstimateItemResponse;
import kr.co.isajjim.domains.estimate.domain.constant.AIStatus;
import kr.co.isajjim.domains.estimate.persistence.entity.Estimate;
import kr.co.isajjim.domains.estimate.persistence.entity.EstimateItem;
import kr.co.isajjim.domains.estimate.persistence.repository.EstimateRepository;
import kr.co.isajjim.domains.furniture.application.dto.FurnitureResponse;
import kr.co.isajjim.domains.image.application.mapper.ImageMapper;
import kr.co.isajjim.domains.image.application.response.ImageResponse;
import kr.co.isajjim.domains.quote.domain.constant.QuoteRequestStatus;
import kr.co.isajjim.domains.quote.persistence.repository.QuoteRequestRepository;
import kr.co.isajjim.domains.user.persistence.entity.UserEntity;
import kr.co.isajjim.global.common.ResponseCode;
import kr.co.isajjim.global.exception.BaseException;
import kr.co.isajjim.global.llm.LlmProvider;
import kr.co.isajjim.global.utils.SearchKeyword;
import kr.co.isajjim.infra.s3.domain.service.S3Service;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@Service
@RequiredArgsConstructor
public class EstimateService {

    private final EstimateRepository estimateRepository;
    private final LlmProvider llmProvider;
    private final QuoteRequestRepository quoteRequestRepository;
    private final S3Service s3Service;

    // 업체가 받은 내용과 달라지지 않도록 견적을 요청한 뒤에는 고객의 수정을 막는다.
    public Estimate getEditable(Long estimateId, Long userId) {
        Estimate estimate = getForUpdate(estimateId);
        estimate.validateOwner(userId);
        if (quoteRequestRepository.existsByEstimateIdAndStatusNot(estimateId, QuoteRequestStatus.CANCELED)) {
            throw new BaseException(ResponseCode.ESTIMATE_LOCKED);
        }
        return estimate;
    }

    public Optional<Estimate> findDetail(Long estimateId) {
        return estimateRepository.findDetailById(estimateId);
    }

    public Estimate getForUpdate(Long estimateId) {
        return estimateRepository.findByIdForUpdate(estimateId)
                .orElseThrow(() -> new BaseException(ResponseCode.NOT_FOUND_ESTIMATE));
    }

    public List<EstimateDetailResponse> getEstimatesByUserId(Long userId) {
        List<Estimate> estimates = estimateRepository.findAllByUserId(userId);
        if (estimates.isEmpty()) {
            return List.of();
        }
        // 각 목록을 한 번씩 읽어 결합한다. 여러 컬렉션을 함께 조인하면 행 수가 곱해진다.
        Map<Long, List<FurnitureResponse>> furniture = new HashMap<>();
        for (var row : estimateRepository.findFurniture(userId)) {
            furniture.computeIfAbsent(row.imageId(), id -> new ArrayList<>()).add(row.value());
        }
        Map<Long, List<ImageResponse>> images = new HashMap<>();
        for (var row : estimateRepository.findImages(userId)) {
            var image = new ImageResponse(row.imageId(), s3Service.generateRoomPhotoReadUrl(row.url()),
                    furniture.getOrDefault(row.imageId(), List.of()));
            images.computeIfAbsent(row.estimateId(), id -> new ArrayList<>()).add(image);
        }
        Map<Long, List<EstimateItemResponse>> items = new HashMap<>();
        for (var row : estimateRepository.findItems(userId)) {
            items.computeIfAbsent(row.estimateId(), id -> new ArrayList<>()).add(row.value());
        }
        return estimates.stream().map(estimate -> EstimateMapper.fromEstimate(estimate,
                images.getOrDefault(estimate.getId(), List.of()), items.getOrDefault(estimate.getId(), List.of())))
                .toList();
    }

    public Page<AdminEstimateResponse> getList(AIStatus status, String keyword, Pageable pageable) {
        return estimateRepository.search(status, SearchKeyword.normalize(keyword), pageable);
    }

    public Estimate createEstimate(EstimateRequest request, UserEntity user) {
        Estimate estimate = EstimateMapper.toEstimate(user);
        request.imageUrls().forEach(url -> estimate.addImage(ImageMapper.toImage(url)));

        return estimateRepository.save(estimate);
    }

    public void updateDefaultInfo(Estimate estimate, EstimateUpdateRequest request) {
        estimate.updateEstimate(request.date());
        if (request.startLocation() != null) {
            estimate.updateStartLocationDetail(request.startLocation());
        }
        if (request.endLocation() != null) {
            estimate.updateEndLocationDetail(request.endLocation());
        }
    }

    public void updateItems(Estimate estimate, EstimateItemUpdateRequest request) {
        estimate.deleteEstimateItem();

        request.items().forEach(itemRequest -> {
            EstimateItem newItem = EstimateItemMapper.toEstimateItem(estimate, itemRequest.category(), itemRequest.type(), itemRequest.quantity());
            estimate.addEstimateItem(newItem);
        });
    }

    public String generateChatSummary(String chatContent) {
        if (chatContent.isBlank() || chatContent.length() > 40_960) {
            throw new BaseException(ResponseCode.INVALID_METHOD_ARGUMENT);
        }
        String prompt = String.format(
                """
                        역할: 이사 전문 상담 요약가
                        대화 내용을 중심으로 이사 견적 확정 사항을 요약해줘. 최종 응답의 앞뒤에 '안녕하세요 이사 전문 상담 요약가입니다 ~를 요약해드릴게요, 편안한 이사 되세요' 등의 미사어구 없이 내용 자체만 요약해줘. 응답은 문단별로 줄바꿈하고, 문단 맨 앞에는 '*'을 넣어서 마크다운을 적용시킬거야.
                        
                        대화 내용:
                        %s""",
                chatContent
        );

        return llmProvider.llmCall(prompt);
    }

    public Estimate getDetail(Long id) {
        return estimateRepository.findDetailById(id)
                .orElseThrow(() -> new BaseException(ResponseCode.NOT_FOUND_ESTIMATE));
    }
}
