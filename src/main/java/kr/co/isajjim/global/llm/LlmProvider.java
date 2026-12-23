package kr.co.isajjim.global.llm;

import com.google.genai.Client;
import com.google.genai.types.GenerateContentConfig;
import com.google.genai.types.HttpOptions;
import com.google.genai.types.HttpRetryOptions;
import kr.co.isajjim.global.common.ResponseCode;
import kr.co.isajjim.global.exception.BaseException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.time.Duration;
import java.util.List;
import java.util.concurrent.Semaphore;
import java.util.stream.Stream;

@Component
public class LlmProvider {

    private static final int MAX_OUTPUT_TOKENS = 8192;
    // SDK는 시간 초과 뒤에도 요청 없이 재시도 간격만 기다리므로, 재시도 대신 대체 모델을 쓴다.
    private static final HttpRetryOptions NO_RETRY = HttpRetryOptions.builder().attempts(1).build();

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
        this.models = Stream.of(model, fallbackModel).filter(StringUtils::hasText).distinct().toList();
        if (models.isEmpty()) {
            throw new IllegalArgumentException("대화 요약 모델(GEMINI_MODEL) 설정이 필요합니다.");
        }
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
        HttpOptions options = HttpOptions.builder()
                .timeout(Math.toIntExact(Math.max(1, timeout.toMillis())))
                .retryOptions(NO_RETRY)
                .build();
        GenerateContentConfig config = GenerateContentConfig.builder()
                .maxOutputTokens(MAX_OUTPUT_TOKENS)
                .httpOptions(options)
                .build();
        return client.models.generateContent(model, prompt, config).text();
    }
}
