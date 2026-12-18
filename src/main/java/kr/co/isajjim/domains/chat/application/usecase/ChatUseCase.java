package kr.co.isajjim.domains.chat.application.usecase;

import kr.co.isajjim.domains.chat.application.dto.response.ChatMessagePageResponse;
import kr.co.isajjim.domains.chat.application.dto.response.ChatRoomResponse;
import kr.co.isajjim.domains.chat.domain.service.ChatService;
import kr.co.isajjim.domains.chat.persistence.entity.ChatRoom;
import kr.co.isajjim.domains.user.domain.service.UserService;
import kr.co.isajjim.domains.user.persistence.repository.UserProfile;
import kr.co.isajjim.global.annotation.UseCase;
import kr.co.isajjim.global.common.ResponseCode;
import kr.co.isajjim.global.exception.BaseException;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@UseCase
@RequiredArgsConstructor
public class ChatUseCase {

    private final ChatService chatService;
    private final UserService userService;

    @Transactional
    public ChatRoomResponse getOrCreateRoom(Long myId, Long targetId) {
        if (targetId == null || targetId <= 0 || myId.equals(targetId)) {
            throw new BaseException(ResponseCode.INVALID_METHOD_ARGUMENT);
        }
        // 서로 반대 방향에서 동시에 열어도 한 방만 생성하도록 두 사용자를 ID 순서로 잠근다.
        UserProfile target = userService.lockChatParticipants(myId, targetId);
        ChatRoom room = chatService.getOrCreateRoom(myId, targetId);
        return ChatRoomResponse.of(room, myId, target);
    }

    public List<ChatRoomResponse> getChatRooms(Long myId) {
        return chatService.getChatRooms(myId);
    }

    private static final int MAX_PAGE_SIZE = 100;

    public ChatMessagePageResponse getMessages(Long roomId, int page, int size, Long userId) {
        if (page < 0 || size <= 0 || (long) page * Math.min(size, MAX_PAGE_SIZE) > Integer.MAX_VALUE) {
            throw new BaseException(ResponseCode.INVALID_METHOD_ARGUMENT);
        }
        Pageable pageable = PageRequest.of(page, Math.min(size, MAX_PAGE_SIZE));
        return ChatMessagePageResponse.from(chatService.getMessages(roomId, userId, pageable));
    }

    public void markAsRead(Long roomId, Long userId) {
        chatService.markAsRead(roomId, userId);
    }
}
