package kr.co.isajjim.global.sse;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class SseProviderTest {

    private final EmitterRepository repository = new EmitterRepository();
    private final SseProvider provider = new SseProvider(repository);

    @DisplayName("분석 완료 알림은 해당 견적서의 구독자에게만 전달된다.")
    @Test
    void completionIsIsolatedAndDrainsOnlyTheTargetEstimate() throws IOException {
        SseEmitter a = mock(SseEmitter.class);
        SseEmitter b = mock(SseEmitter.class);
        SseEmitter other = mock(SseEmitter.class);
        repository.add(1L, a);
        repository.add(1L, b);
        repository.add(11L, other);

        provider.complete(1L, "COMPLETED");
        provider.complete(1L, "COMPLETED");

        for (SseEmitter emitter : List.of(a, b)) {
            verify(emitter).send(any(SseEmitter.SseEventBuilder.class));
            verify(emitter).complete();
        }
        verifyNoInteractions(other);
        assertThat(repository.drain(1L)).isEmpty();
        assertThat(repository.drain(11L)).containsExactly(other);
    }

    @DisplayName("한 구독자에게 전송이 실패해도 다른 구독자에게는 전달되고, 실패한 연결은 정리된다.")
    @Test
    void failedSubscriberDoesNotInterruptDeliveryOrRetainReferences() throws Exception {
        SseEmitter dead = mock(SseEmitter.class);
        SseEmitter live = mock(SseEmitter.class);
        doThrow(new IOException()).when(dead).send(any(SseEmitter.SseEventBuilder.class));
        repository.add(23L, dead);
        repository.add(23L, live);
        provider.complete(23L, "FAILED");
        verify(live).complete();
        assertThat(repository.drain(23L)).isEmpty();
    }

    @DisplayName("같은 시각에 구독해도 연결은 각각 저장되고, 견적서별 구독 수는 제한된다.")
    @Test
    void sameMillisecondSubscriptionsAreDistinctAndLimited() {
        List<SseEmitter> subscribers = new ArrayList<>();
        for (int i = 0; i < EmitterRepository.MAX_PER_ESTIMATE; i++) {
            subscribers.add(provider.createEmitter(7L));
        }
        assertThatThrownBy(() -> provider.createEmitter(7L))
                .isInstanceOf(kr.co.isajjim.global.exception.BaseException.class);
        repository.remove(7L, subscribers.remove(0));
        subscribers.add(provider.createEmitter(7L));
        assertThat(repository.drain(7L)).containsExactlyInAnyOrderElementsOf(subscribers);
    }

    @DisplayName("구독과 완료 알림이 동시에 일어나도 새 구독 연결을 잃지 않는다.")
    @Test
    void concurrentRegistrationAndDrainNeverLoseANewConnection() throws Exception {
        var executor = Executors.newFixedThreadPool(2);
        try {
            for (long id = 1; id < 200; id++) {
                long key = id;
                SseEmitter emitter = new SseEmitter();
                CountDownLatch start = new CountDownLatch(1);
                var save = executor.submit(() -> { start.await(); repository.add(key, emitter); return null; });
                var first = executor.submit(() -> { start.await(); return repository.drain(key); });
                start.countDown();
                save.get(3, TimeUnit.SECONDS);
                List<SseEmitter> all = new ArrayList<>(first.get(3, TimeUnit.SECONDS));
                all.addAll(repository.drain(key));
                assertThat(all).containsExactly(emitter);
            }
        } finally {
            executor.shutdownNow();
        }
    }
}
