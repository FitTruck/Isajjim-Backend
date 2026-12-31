package kr.co.isajjim.global.llm;

import com.google.genai.Client;
import com.google.genai.errors.ApiException;
import com.google.genai.errors.GenAiIOException;
import com.google.genai.types.HttpOptions;
import com.google.genai.types.HttpRetryOptions;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.time.Duration;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;

/**
 * Gemini 요청을 키와 모델 순서대로 시도한다. 키가 거절되면(크레딧 소진 등) 바로 다음 키로 넘어가고,
 * 일시적인 오류면 같은 키의 다른 모델을 먼저 써 본다.
 */
@Slf4j
@Component
public class GeminiCaller {

    // 다른 모델이면 성공할 수 있는 상태 코드
    private static final Set<Integer> UNAVAILABLE_STATUSES = Set.of(404, 408, 429, 500, 502, 503, 504);
    // 다른 키라면 성공할 수 있는 상태 코드. 키가 막혔거나 크레딧이 없다.
    private static final Set<Integer> KEY_REJECTED_STATUSES = Set.of(401, 402, 403);
    // 잘못됐거나 만료된 키는 잘못된 요청과 같은 400으로 거절되고, SDK는 사유를 오류 메시지 끝에만 붙여 준다.
    private static final String INVALID_KEY_REASON = "API_KEY_INVALID";

    // SDK는 시간 초과 뒤에도 요청 없이 재시도 간격만 기다리므로, 재시도 대신 대체 모델을 쓴다.
    private static final HttpRetryOptions NO_RETRY = HttpRetryOptions.builder().attempts(1).build();

    private final List<Client> clients;

    public GeminiCaller(List<Client> clients) {
        this.clients = List.copyOf(clients);
    }

    /** 키 하나와 모델 하나로 보내는 요청. 답을 쓸 수 없으면 {@link UnusableAnswerException}을 던진다. */
    @FunctionalInterface
    public interface Request<T> {
        T send(Client client, String model, Duration timeout);
    }

    /** 먼저 쓸 모델과 대체 모델. 비어 있거나 같은 모델은 뺀다. */
    public static List<String> models(String model, String fallbackModel, String missingMessage) {
        List<String> models = Stream.of(model, fallbackModel).filter(StringUtils::hasText).distinct().toList();
        if (models.isEmpty()) {
            throw new IllegalArgumentException(missingMessage);
        }
        return models;
    }

    public static HttpOptions httpOptions(Duration timeout) {
        return HttpOptions.builder()
                .timeout(Math.toIntExact(Math.max(1, timeout.toMillis())))
                .retryOptions(NO_RETRY)
                .build();
    }

    /** 처음 성공한 답을 돌려준다. 모두 실패하면 마지막 오류를 그대로 던진다. */
    public <T> T call(String task, List<String> models, Duration timeLimit, Request<T> request) {
        long deadline = System.nanoTime() + timeLimit.toNanos();
        Set<String> unusableModels = new HashSet<>();
        RuntimeException failure = null;
        String failed = null;
        for (int key = 0; key < clients.size(); key++) {
            List<String> candidates = models.stream().filter(model -> !unusableModels.contains(model)).toList();
            for (int i = 0; i < candidates.size(); i++) {
                String model = candidates.get(i);
                Duration left = Duration.ofNanos(deadline - System.nanoTime());
                if (key > 0 && left.compareTo(timeLimit.dividedBy(10)) < 0) {
                    throw failure;
                }
                if (failure != null) {
                    log.warn("Gemini 대체. task={}, failed={}, reason={}, next=키{} {}", task, failed, reason(failure), key + 1, model);
                }
                failed = "키" + (key + 1) + " " + model;
                try {
                    // 이 키에 남은 모델끼리 시간을 나눈다. 시간 초과가 이어지면 다음 키까지 가지 않는다.
                    return request.send(clients.get(key), model, left.dividedBy(candidates.size() - i));
                } catch (ApiException e) {
                    failure = e;
                    if (isKeyRejected(e)) {
                        break;
                    }
                    if (!UNAVAILABLE_STATUSES.contains(e.code())) {
                        throw e;
                    }
                } catch (GenAiIOException e) {
                    failure = e;
                } catch (UnusableAnswerException e) {
                    failure = e;
                    unusableModels.add(model);
                }
            }
        }
        throw failure;
    }

    private static boolean isKeyRejected(ApiException e) {
        return KEY_REJECTED_STATUSES.contains(e.code())
                || e.code() == 400 && e.message().contains(INVALID_KEY_REASON);
    }

    /** 제공자의 오류 본문에는 요청 내용이 섞일 수 있어 로그에 남기지 않는다. */
    private static String reason(RuntimeException failure) {
        if (failure instanceof ApiException e) {
            return "HTTP " + e.code();
        }
        return failure instanceof UnusableAnswerException ? failure.getMessage() : "연결 실패 또는 시간 초과";
    }
}
