package kr.co.isajjim.infra.ai.photo;

import com.google.genai.Client;
import com.google.genai.errors.ApiException;
import com.google.genai.errors.GenAiIOException;
import com.google.genai.types.Candidate;
import com.google.genai.types.Content;
import com.google.genai.types.GenerateContentConfig;
import com.google.genai.types.GenerateContentResponse;
import com.google.genai.types.GenerateContentResponsePromptFeedback;
import com.google.genai.types.HttpOptions;
import com.google.genai.types.HttpRetryOptions;
import com.google.genai.types.Part;
import com.google.genai.types.ThinkingConfig;
import com.google.genai.types.ThinkingLevel;
import kr.co.isajjim.global.llm.GeminiCaller;
import kr.co.isajjim.global.llm.UnusableAnswerException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;

/** 사진 한 장을 Gemini에 보내 가구 목록을 받는다. 첫 모델이 답하지 못하면 대체 모델과 다음 키를 차례로 쓴다. */
@Slf4j
@Component
@ConditionalOnProperty(name = "infra.ai.mode", havingValue = "gemini")
class GeminiVision {

    private static final Duration TIME_LIMIT = Duration.ofSeconds(90);
    private static final int MAX_OUTPUT_TOKENS = 16_384;
    // 답변이 잘리거나 깨진 경우. STOP도 아니고 여기에도 없으면 사진을 거절한 것으로 본다.
    private static final Set<String> UNFINISHED = Set.of("MAX_TOKENS", "MALFORMED_RESPONSE");
    private static final HttpRetryOptions NO_RETRY = HttpRetryOptions.builder().attempts(1).build();

    private final GeminiCaller gemini;
    private final List<String> models;
    private final String prompt;
    private final Object schema;

    GeminiVision(GeminiCaller gemini, @Value("${infra.ai.gemini.model}") String model,
                 @Value("${infra.ai.gemini.fallback-model:}") String fallbackModel) {
        this.gemini = gemini;
        this.models = Stream.of(model, fallbackModel).filter(StringUtils::hasText).distinct().toList();
        if (models.isEmpty()) {
            throw new IllegalArgumentException("사진 분석 모델(AI_GEMINI_MODEL) 설정이 필요합니다.");
        }
        this.prompt = resource("gemini/room-prompt.txt").strip();
        this.schema = JsonMapper.shared().readValue(resource("gemini/room-schema.json"), Map.class);
    }

    List<Detection> detect(byte[] jpeg, Photo.PixelSize size, Long imageId) {
        try {
            return gemini.call("사진 분석 imageId=" + imageId, models, TIME_LIMIT, (client, model, timeout) -> {
                GenerateContentResponse response = request(client, model, jpeg, timeout);
                logUsage(model, imageId, response);
                return RoomAnswer.parse(answer(response), size);
            });
        } catch (ApiException e) {
            throw new PhotoAnalysisException("Gemini HTTP " + e.code());
        } catch (GenAiIOException e) {
            throw new PhotoAnalysisException("Gemini 연결 실패 또는 시간 초과");
        } catch (UnusableAnswerException e) {
            throw new PhotoAnalysisException(e.getMessage());
        }
    }

    private GenerateContentResponse request(Client client, String model, byte[] jpeg, Duration timeout) {
        GenerateContentConfig config = GenerateContentConfig.builder()
                .responseMimeType("application/json")
                .responseJsonSchema(schema)
                .thinkingConfig(ThinkingConfig.builder().thinkingLevel(ThinkingLevel.Known.LOW))
                .maxOutputTokens(MAX_OUTPUT_TOKENS)
                .httpOptions(HttpOptions.builder()
                        .timeout(Math.toIntExact(Math.max(1, timeout.toMillis())))
                        .retryOptions(NO_RETRY))
                .build();
        Content content = Content.fromParts(Part.fromBytes(jpeg, "image/jpeg"), Part.fromText(prompt));
        return client.models.generateContent(model, content, config);
    }

    /** 끝까지 작성된 답변만 돌려준다. 빈 목록도 명시적인 답변이어야 빈 방으로 인정한다. */
    private static String answer(GenerateContentResponse response) {
        if (response.promptFeedback().flatMap(GenerateContentResponsePromptFeedback::blockReason).isPresent()) {
            throw new PhotoAnalysisException("Gemini가 사진을 거절함");
        }
        List<Candidate> candidates = response.candidates().orElse(List.of());
        String finishReason = candidates.size() == 1
                ? candidates.get(0).finishReason().map(Object::toString).orElse("") : "";
        if (finishReason.isEmpty() || UNFINISHED.contains(finishReason)) {
            throw new UnusableAnswerException("완료되지 않은 답변");
        }
        if (!finishReason.equals("STOP")) {
            throw new PhotoAnalysisException("Gemini가 답변을 중단함");
        }
        StringBuilder answer = new StringBuilder();
        candidates.get(0).content().flatMap(Content::parts).orElse(List.of()).stream()
                .filter(part -> !part.thought().orElse(false))
                .forEach(part -> part.text().ifPresent(answer::append));
        return answer.toString();
    }

    private static void logUsage(String model, Long imageId, GenerateContentResponse response) {
        response.usageMetadata().ifPresent(usage -> log.info(
                "gemini_usage model={} imageId={} prompt={} candidates={} thoughts={} cached={} total={}",
                model, imageId, usage.promptTokenCount().orElse(null), usage.candidatesTokenCount().orElse(null),
                usage.thoughtsTokenCount().orElse(null), usage.cachedContentTokenCount().orElse(null),
                usage.totalTokenCount().orElse(null)));
    }

    private static String resource(String path) {
        try {
            return new ClassPathResource(path).getContentAsString(StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }
}
