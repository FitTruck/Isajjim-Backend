package kr.co.isajjim.global.sse;

import kr.co.isajjim.global.common.ResponseCode;
import kr.co.isajjim.global.exception.BaseException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.util.concurrent.atomic.AtomicLong;

@Component
@RequiredArgsConstructor
public class SseProvider {

    private static final long DEFAULT_TIMEOUT = 10 * 60 * 1000L;
    private final AtomicLong eventSequence = new AtomicLong();
    private final EmitterRepository repository;

    public SseEmitter createEmitter(Long estimateId) {
        SseEmitter emitter = new SseEmitter(DEFAULT_TIMEOUT);
        Runnable remove = () -> repository.remove(estimateId, emitter);
        emitter.onCompletion(remove);
        emitter.onTimeout(remove);
        emitter.onError(error -> remove.run());

        // 등록보다 먼저 초기 이벤트를 준비해야 완료 알림이 먼저 도착하지 않는다.
        try {
            send(emitter, estimateId, "EventStream Created.");
        } catch (IOException | IllegalStateException e) {
            throw new BaseException(ResponseCode.INTERNAL_SERVER_ERROR);
        }
        repository.add(estimateId, emitter);
        return emitter;
    }

    public void discard(Long estimateId, SseEmitter emitter) {
        repository.remove(estimateId, emitter);
        emitter.complete();
    }

    public void complete(Long estimateId, String status) {
        for (SseEmitter emitter : repository.drain(estimateId)) {
            try {
                send(emitter, estimateId, status);
                emitter.complete();
            } catch (IOException | IllegalStateException ignored) {
                // 컨테이너가 연결 종료를 처리한다. 나머지 구독자에게 계속 전송한다.
            }
        }
    }

    private void send(SseEmitter emitter, Long estimateId, String data) throws IOException {
        emitter.send(SseEmitter.event()
                .id(estimateId + ":" + eventSequence.incrementAndGet())
                .name("sse")
                .data(data));
    }
}
