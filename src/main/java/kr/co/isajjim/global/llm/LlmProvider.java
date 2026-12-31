package kr.co.isajjim.global.llm;

import com.google.genai.Client;
import com.google.genai.types.GenerateContentConfig;
import kr.co.isajjim.global.common.ResponseCode;
import kr.co.isajjim.global.exception.BaseException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.List;
import java.util.concurrent.Semaphore;

@Component
public class LlmProvider {

    private static final int MAX_OUTPUT_TOKENS = 8192;

    private final GeminiCaller gemini;
    private final List<String> models;
    private final Duration timeLimit;
    private final Semaphore permits;

    public LlmProvider(GeminiCaller gemini, @Value("${infra.google.gemini.model}") String model,
                       @Value("${infra.google.gemini.fallback-model:}") String fallbackModel,
                       @Value("${rest-client.read-timeout}") int timeLimitSeconds,
                       @Value("${limits.concurrent-summaries:8}") int concurrentSummaries) {
        if (concurrentSummaries <= 0) {
            throw new IllegalArgumentException("동시 대화 요약 수는 양수여야 합니다.");
        }
        this.gemini = gemini;
        this.models = GeminiCaller.models(model, fallbackModel, "대화 요약 모델(GEMINI_MODEL) 설정이 필요합니다.");
        this.timeLimit = Duration.ofSeconds(timeLimitSeconds);
        this.permits = new Semaphore(concurrentSummaries);
    }

    public String llmCall(String prompt) {
        // 여러 사용자의 긴 요청이 동시에 들어와도 요약 대기열에 원문을 쌓지 않는다.
        if (!permits.tryAcquire()) {
            throw new BaseException(ResponseCode.TOO_MANY_REQUESTS);
        }
        try {
            return gemini.call("대화 요약", models, timeLimit,
                    (client, model, timeout) -> generate(client, model, prompt, timeout));
        } finally {
            permits.release();
        }
    }

    private static String generate(Client client, String model, String prompt, Duration timeout) {
        GenerateContentConfig config = GenerateContentConfig.builder()
                .maxOutputTokens(MAX_OUTPUT_TOKENS)
                .httpOptions(GeminiCaller.httpOptions(timeout))
                .build();
        return client.models.generateContent(model, prompt, config).text();
    }
}
