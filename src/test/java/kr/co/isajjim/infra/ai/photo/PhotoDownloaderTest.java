package kr.co.isajjim.infra.ai.photo;

import com.sun.net.httpserver.HttpServer;
import kr.co.isajjim.global.config.restclient.RestClientConfig;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class PhotoDownloaderTest {

    private final AtomicInteger requests = new AtomicInteger();
    private final PhotoDownloader downloader = new PhotoDownloader(
            new RestClientConfig().restClient(new RestClientConfig().outboundRequestFactory(5, 5)));
    private HttpServer server;
    private int failures;
    private int failureStatus;
    private int cuts;
    private boolean endless;
    private long length;
    private final byte[] photo = new byte[100_000];

    @BeforeEach
    void start() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", request -> {
            try (request) {
                if (requests.incrementAndGet() <= failures) {
                    request.getResponseHeaders().set("Location", "/elsewhere");
                    request.sendResponseHeaders(failureStatus, -1);
                    return;
                }
                request.sendResponseHeaders(200, endless ? length : photo.length);
                if (requests.get() <= cuts) {
                    request.getResponseBody().write(photo, 0, photo.length / 2);
                    return;
                }
                do {
                    request.getResponseBody().write(photo);
                } while (endless);
            }
        });
        server.start();
    }

    @AfterEach
    void stop() {
        server.stop(0);
    }

    @DisplayName("저장소가 잠시 응답하지 못하면 다시 내려받는다.")
    @Test
    void retriesTemporaryFailures() {
        failures = 1;
        failureStatus = 503;
        assertThat(download()).isEqualTo(photo);
        assertThat(requests).hasValue(2);
    }

    @DisplayName("사진을 받다가 연결이 끊기면 잘린 사진을 쓰지 않고 다시 내려받는다.")
    @Test
    void retriesCutDownloads() {
        cuts = 1;
        assertThat(download()).isEqualTo(photo);
        assertThat(requests).hasValue(2);
    }

    @DisplayName("사진이 없거나 권한이 없거나 다른 주소로 보내면 다시 시도하지 않고 실패한다.")
    @ParameterizedTest
    @ValueSource(ints = {302, 403, 404})
    void failsWithoutRetryForPermanentErrors(int status) {
        failures = 1;
        failureStatus = status;
        assertThatThrownBy(this::download).isInstanceOf(PhotoAnalysisException.class).hasMessageContaining("" + status);
        assertThat(requests).hasValue(1);
    }

    @DisplayName("20MB가 넘는 파일은 크기를 미리 알리지 않아도 나머지를 받지 않고 바로 실패한다.")
    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void stopsReadingOversizedFiles(boolean announced) {
        endless = true;
        length = announced ? 20L * 1024 * 1024 * 1024 : 0;
        assertThatThrownBy(this::download).isInstanceOf(PhotoAnalysisException.class);
        assertThat(requests).hasValue(1);
    }

    private byte[] download() {
        return downloader.download("http://127.0.0.1:" + server.getAddress().getPort() + "/room/1/photo.jpg");
    }
}
