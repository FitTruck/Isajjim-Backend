package kr.co.isajjim.infra.ai.domain.service;

import kr.co.isajjim.domains.estimate.domain.service.EstimateAnalysisService;
import kr.co.isajjim.domains.furniture.domain.constant.FurnitureLabel;
import kr.co.isajjim.domains.furniture.domain.constant.FurnitureType;
import kr.co.isajjim.domains.image.application.response.ImageAnalysisDto;
import kr.co.isajjim.infra.ai.application.dto.AIAnalysisResponse;
import kr.co.isajjim.infra.ai.domain.constant.AiMode;
import kr.co.isajjim.infra.ai.photo.PhotoAnalyzer;
import kr.co.isajjim.global.config.security.CallbackAuthorization;
import kr.co.isajjim.global.utils.SecureEndpoint;
import com.fasterxml.jackson.annotation.JsonProperty;
import kr.co.isajjim.infra.s3.domain.service.S3Service;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

import java.util.List;
import java.util.Map;

@Slf4j
@Service
public class AIService {

    private final AiMode mode;
    private final ObjectProvider<PhotoAnalyzer> photoAnalyzer;
    private final RestClient restClient;
    private final EstimateAnalysisService analysis;
    private final S3Service s3Service;

    public AIService(RestClient restClient, EstimateAnalysisService analysis, S3Service s3Service,
                     @Value("${infra.ai.base-url}") String url,
                     @Value("${infra.ai.mode}") AiMode mode,
                     ObjectProvider<PhotoAnalyzer> photoAnalyzer,
                     @Value("${auth.internal-token:}") String token) {
        if (mode == null) {
            throw new IllegalArgumentException("AI_MODE에 gemini, server, mock 중 하나를 설정해야 합니다.");
        }
        this.mode = mode;
        this.photoAnalyzer = photoAnalyzer;
        this.analysis = analysis;
        this.s3Service = s3Service;
        this.restClient = mode == AiMode.SERVER ? restClient.mutate()
                .baseUrl(SecureEndpoint.requireHttps(url))
                .defaultHeader(CallbackAuthorization.HEADER, token)
                .build() : restClient;
    }

    public void analyzeFurniture(Long estimateId, List<ImageAnalysisDto> images) {
        if (!analysis.start(estimateId)) {
            return;
        }
        // PROCESSING을 먼저 커밋하고 외부 요청 중에는 DB 커넥션을 점유하지 않는다.
        try {
            switch (mode) {
                case GEMINI -> analysis.finish(estimateId,
                        photoAnalyzer.getObject().analyze(images, () -> analysis.isProcessing(estimateId)));
                case SERVER -> requestAnalysis(estimateId, images);
                case MOCK -> analysis.finish(estimateId, mockResponse(images));
            }
        } catch (RuntimeException e) {
            log.warn("AI 분석 실패. estimateId={}, error={}", estimateId, e.getClass().getSimpleName());
            analysis.fail(estimateId);
        } catch (Error e) {
            analysis.fail(estimateId);
            throw e;
        }
    }

    private void requestAnalysis(Long estimateId, List<ImageAnalysisDto> images) {
        List<ImageAnalysisDto> signed = images.stream()
                .map(image -> new ImageAnalysisDto(image.id(), s3Service.generateRoomPhotoReadUrl(image.url())))
                .toList();
        var response = restClient.post()
                .uri("/analyze-furniture")
                .body(Map.of("estimate_id", estimateId, "image_urls", signed))
                .retrieve()
                .toEntity(AnalysisAccepted.class);
        AnalysisAccepted accepted = response.getBody();
        if (!response.getStatusCode().is2xxSuccessful() || accepted == null || !accepted.success()
                || !estimateId.equals(accepted.estimateId()) || !"processing".equals(accepted.status())) {
            analysis.fail(estimateId);
        }
    }

    private record AnalysisAccepted(boolean success, @JsonProperty("estimate_id") Long estimateId, String status) {}

    private AIAnalysisResponse mockResponse(List<ImageAnalysisDto> images) {
        List<AIAnalysisResponse.FurnitureInfo> objects = List.of(
                new AIAnalysisResponse.FurnitureInfo(FurnitureLabel.SOFA, FurnitureType.THREE_SEATER_SOFA,
                        180.0, 85.0, 90.0, 0.45, 0.55),
                new AIAnalysisResponse.FurnitureInfo(FurnitureLabel.DESK, FurnitureType.DESK_NO_DRAWER,
                        120.0, 60.0, 75.0, 0.25, 0.30)
        );
        return new AIAnalysisResponse(images.stream()
                .map(image -> new AIAnalysisResponse.ImageResult(image.id(), objects))
                .toList(), null);
    }
}
