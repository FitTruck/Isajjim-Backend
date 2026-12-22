package kr.co.isajjim.global.llm;

import com.google.genai.Client;
import com.google.genai.types.GenerateContentConfig;
import kr.co.isajjim.global.common.ResponseCode;
import kr.co.isajjim.global.exception.BaseException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.concurrent.Semaphore;

@Component
public class LlmProvider {

    private static final GenerateContentConfig SUMMARY_CONFIG = GenerateContentConfig.builder()
            .maxOutputTokens(8192)
            .build();

    private final Client client;
    private final String model;
    private final Semaphore permits;

    public LlmProvider(Client client, @Value("${infra.google.gemini.model}") String model,
                       @Value("${limits.concurrent-summaries:8}") int concurrentSummaries) {
        if (concurrentSummaries <= 0) {
            throw new IllegalArgumentException("동시 대화 요약 수는 양수여야 합니다.");
        }
        this.client = client;
        this.model = model;
        this.permits = new Semaphore(concurrentSummaries);
    }

    public String llmCall(String prompt) {
        // 여러 사용자의 긴 요청이 동시에 들어와도 요약 대기열에 원문을 쌓지 않는다.
        if (!permits.tryAcquire()) {
            throw new BaseException(ResponseCode.TOO_MANY_REQUESTS);
        }
        try {
            return client.models.generateContent(model, prompt, SUMMARY_CONFIG).text();
        } finally {
            permits.release();
        }
    }
}
