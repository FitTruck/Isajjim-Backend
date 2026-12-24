package kr.co.isajjim.infra.ai.photo;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.client.ClientHttpResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.time.Duration;
import java.util.List;
import java.util.Set;

/**
 * 업로드된 사진을 내려받는다. 한 장만 실패해도 견적 전체가 실패하므로 짧은 저장소 장애는 다시 시도한다.
 * 주소는 견적을 만들 때 사용자의 업로드 폴더로 제한되며, 리디렉션은 따라가지 않는다.
 */
@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(name = "infra.ai.mode", havingValue = "gemini")
class PhotoDownloader {

    private static final int MAX_BYTES = 20 * 1024 * 1024;
    private static final int CHUNK_BYTES = 64 * 1024;
    private static final Duration TIME_LIMIT = Duration.ofSeconds(30);
    private static final Set<Integer> TEMPORARY_STATUSES = Set.of(408, 429, 500, 502, 503, 504);
    private static final List<Duration> RETRY_DELAYS = List.of(Duration.ofSeconds(1), Duration.ofSeconds(2));

    private static class TemporaryFailure extends PhotoAnalysisException {
        TemporaryFailure(String message) {
            super(message);
        }
    }

    private final RestClient restClient;

    byte[] download(String url) {
        for (Duration delay : RETRY_DELAYS) {
            try {
                return request(url);
            } catch (TemporaryFailure e) {
                log.warn("사진 다운로드 재시도. reason={}", e.getMessage());
                pause(delay);
            }
        }
        return request(url);
    }

    private byte[] request(String url) {
        try {
            return restClient.get().uri(URI.create(url)).exchange((request, response) -> {
                HttpStatusCode status = response.getStatusCode();
                if (TEMPORARY_STATUSES.contains(status.value())) {
                    throw new TemporaryFailure("사진 저장소 HTTP " + status.value());
                }
                if (status.value() != 200) {
                    throw new PhotoAnalysisException("사진 저장소 HTTP " + status.value());
                }
                return read(response);
            });
        } catch (ResourceAccessException e) {
            throw new TemporaryFailure("사진 저장소 연결 실패");
        }
    }

    /** 연결의 읽기 제한 시간은 한 번 읽을 때마다 새로 재므로 전체 시간을 따로 제한한다. */
    private static byte[] read(ClientHttpResponse response) throws IOException {
        long deadline = System.nanoTime() + TIME_LIMIT.toNanos();
        long expected = response.getHeaders().getContentLength();
        // 다 읽지 않고 끝내면 RestClient가 나머지를 끝까지 받으므로 스트림을 먼저 닫는다.
        try (InputStream body = response.getBody()) {
            if (expected > MAX_BYTES) {
                throw new PhotoAnalysisException("사진 용량 초과");
            }
            var file = new ByteArrayOutputStream((int) Math.max(expected, CHUNK_BYTES));
            byte[] chunk = new byte[CHUNK_BYTES];
            for (int count = body.read(chunk); count >= 0; count = body.read(chunk)) {
                if (file.size() + count > MAX_BYTES) {
                    throw new PhotoAnalysisException("사진 용량 초과");
                }
                if (System.nanoTime() > deadline) {
                    throw new TemporaryFailure("사진 다운로드 시간 초과");
                }
                file.write(chunk, 0, count);
            }
            if (expected >= 0 && file.size() != expected) {
                throw new TemporaryFailure("사진 다운로드 중 연결 끊김");
            }
            return file.toByteArray();
        }
    }

    private static void pause(Duration delay) {
        try {
            Thread.sleep(delay.toMillis());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new PhotoAnalysisException("사진 다운로드 중단");
        }
    }
}
