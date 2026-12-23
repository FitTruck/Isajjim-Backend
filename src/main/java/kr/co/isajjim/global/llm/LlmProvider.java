package kr.co.isajjim.global.llm;

import com.google.genai.Client;
import com.google.genai.errors.ApiException;
import com.google.genai.errors.GenAiIOException;
import com.google.genai.types.GenerateContentConfig;
import com.google.genai.types.HttpOptions;
import com.google.genai.types.HttpRetryOptions;
import kr.co.isajjim.global.common.ResponseCode;
import kr.co.isajjim.global.exception.BaseException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.time.Duration;
import java.util.Set;
import java.util.concurrent.Semaphore;

@Slf4j
@Component
public class LlmProvider {

    private static final int MAX_OUTPUT_TOKENS = 8192;
    // 다른 모델이면 성공할 수 있는 상태 코드. 잘못된 요청이나 인증 오류는 모델을 바꿔도 실패하므로 제외한다.
    private static final Set<Integer> UNAVAILABLE_STATUSES = Set.of(404, 408, 429, 500, 502, 503, 504);
    // SDK는 시간 초과 뒤에도 요청 없이 재시도 간격만 기다리므로, 재시도 대신 대체 모델을 쓴다.
    private static final HttpRetryOptions NO_RETRY = HttpRetryOptions.builder().attempts(1).build();

    private final Client client;
    private final String model;
    private final String fallbackModel;
    private final Duration timeLimit;
    private final Semaphore permits;

    public LlmProvider(Client client, @Value("${infra.google.gemini.model}") String model,
                       @Value("${infra.google.gemini.fallback-model:}") String fallbackModel,
                       @Value("${rest-client.read-timeout}") int timeLimitSeconds,
                       @Value("${limits.concurrent-summaries:8}") int concurrentSummaries) {
        if (concurrentSummaries <= 0) {
            throw new IllegalArgumentException("동시 대화 요약 수는 양수여야 합니다.");
        }
        this.client = client;
        this.model = model;
        this.fallbackModel = StringUtils.hasText(fallbackModel) && !fallbackModel.equals(model) ? fallbackModel : null;
        this.timeLimit = Duration.ofSeconds(timeLimitSeconds);
        this.permits = new Semaphore(concurrentSummaries);
    }

    public String llmCall(String prompt) {
        // 여러 사용자의 긴 요청이 동시에 들어와도 요약 대기열에 원문을 쌓지 않는다.
        if (!permits.tryAcquire()) {
            throw new BaseException(ResponseCode.TOO_MANY_REQUESTS);
        }
        try {
            return generate(prompt);
        } finally {
            permits.release();
        }
    }

    // 첫 모델에는 제한 시간의 절반만, 대체 모델에는 남은 시간을 모두 써서 전체 제한 시간을 지킨다.
    private String generate(String prompt) {
        if (fallbackModel == null) {
            return generate(model, prompt, timeLimit);
        }
        long start = System.nanoTime();
        String reason;
        try {
            return generate(model, prompt, timeLimit.dividedBy(2));
        } catch (ApiException e) {
            if (!UNAVAILABLE_STATUSES.contains(e.code())) {
                throw e;
            }
            reason = String.valueOf(e.code());
        } catch (GenAiIOException e) {
            reason = "연결 실패 또는 시간 초과";
        }
        log.warn("대화 요약 모델 대체. model={}, reason={}, next={}", model, reason, fallbackModel);
        return generate(fallbackModel, prompt, timeLimit.minusNanos(System.nanoTime() - start));
    }

    private String generate(String model, String prompt, Duration timeout) {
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
