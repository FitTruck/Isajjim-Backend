package kr.co.isajjim.global.sse;

import kr.co.isajjim.global.common.ResponseCode;
import kr.co.isajjim.global.exception.BaseException;
import org.springframework.stereotype.Repository;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

@Repository
public class EmitterRepository {

    static final int MAX_PER_ESTIMATE = 8;

    // 같은 견적의 집합은 compute 안에서만 변경한다. 분리한 집합은 전송 중에 변경되지 않는다.
    private final ConcurrentHashMap<Long, Set<SseEmitter>> subscribers = new ConcurrentHashMap<>();

    public void add(Long estimateId, SseEmitter emitter) {
        subscribers.compute(estimateId, (key, current) -> {
            Set<SseEmitter> group = current == null ? new HashSet<>() : current;
            if (group.size() >= MAX_PER_ESTIMATE) {
                throw new BaseException(ResponseCode.TOO_MANY_REQUESTS);
            }
            group.add(emitter);
            return group;
        });
    }

    public void remove(Long estimateId, SseEmitter emitter) {
        subscribers.computeIfPresent(estimateId, (key, group) -> {
            group.remove(emitter);
            return group.isEmpty() ? null : group;
        });
    }

    public Set<SseEmitter> drain(Long estimateId) {
        Set<SseEmitter> group = subscribers.remove(estimateId);
        return group == null ? Set.of() : group;
    }
}
