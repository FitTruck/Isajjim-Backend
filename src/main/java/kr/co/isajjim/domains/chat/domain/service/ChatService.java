package kr.co.isajjim.domains.chat.domain.service;

import kr.co.isajjim.domains.chat.application.dto.request.ChatMessageRequest;
import kr.co.isajjim.domains.chat.application.dto.response.ChatMessageResponse;
import kr.co.isajjim.domains.chat.application.dto.response.ChatRoomUpdateEvent;
import kr.co.isajjim.domains.chat.application.dto.response.ChatRoomResponse;
import kr.co.isajjim.domains.chat.domain.constant.MessageType;
import kr.co.isajjim.domains.chat.domain.event.ChatMessageSent;
import kr.co.isajjim.domains.chat.persistence.entity.ChatMessage;
import kr.co.isajjim.domains.chat.persistence.entity.ChatRoom;
import kr.co.isajjim.domains.chat.persistence.repository.ChatMessageRepository;
import kr.co.isajjim.domains.chat.persistence.repository.ChatRoomRepository;
import kr.co.isajjim.global.common.ResponseCode;
import kr.co.isajjim.global.exception.BaseException;
import kr.co.isajjim.infra.s3.domain.constant.S3Folder;
import kr.co.isajjim.infra.s3.domain.service.S3Service;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Slice;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ChatService {

    private final ChatRoomRepository chatRoomRepository;
    private final ChatMessageRepository chatMessageRepository;
    private final ApplicationEventPublisher events;
    private final S3Service s3Service;

    @Transactional
    public void sendMessage(Long roomId, Long senderId, ChatMessageRequest request) {
        if (request.type() == MessageType.IMAGE) {
            s3Service.validateFileUrl(request.content(), S3Folder.CHAT, senderId);
        }
        ChatRoom room = participantRoomForUpdate(roomId, senderId);
        ChatMessage message = chatMessageRepository.save(
                ChatMessage.create(room, senderId, request.content(), request.type()));
        room.updateLastMessage(request.type() == MessageType.IMAGE ? MessageType.IMAGE.label : request.content());
        room.incrementUnreadCount(senderId);

        Long recipientId = room.getRecipientId(senderId);
        events.publishEvent(new ChatMessageSent(ChatMessageResponse.from(message), recipientId,
                ChatRoomUpdateEvent.of(room, senderId), ChatRoomUpdateEvent.of(room, recipientId)));
    }

    @Transactional
    public ChatRoom getOrCreateRoom(Long myId, Long targetId) {
        return chatRoomRepository.findByParticipants(myId, targetId)
                .orElseGet(() -> chatRoomRepository.save(ChatRoom.create(myId, targetId)));
    }

    public List<ChatRoomResponse> getChatRooms(Long userId) {
        return chatRoomRepository.findViewsByParticipant(userId);
    }

    public Slice<ChatMessage> getMessages(Long roomId, Long userId, Pageable pageable) {
        ChatRoom room = chatRoomRepository.findById(roomId)
                .orElseThrow(() -> new BaseException(ResponseCode.NOT_FOUND_CHAT_ROOM));
        validateParticipant(room, userId);
        return chatMessageRepository.findByChatRoomIdOrderByCreatedDateDescIdDesc(roomId, pageable);
    }

    @Transactional
    public void markAsRead(Long roomId, Long userId) {
        participantRoomForUpdate(roomId, userId).resetUnreadCount(userId);
    }

    private ChatRoom participantRoomForUpdate(Long id, Long userId) {
        ChatRoom room = chatRoomRepository.findForUpdate(id)
                .orElseThrow(() -> new BaseException(ResponseCode.NOT_FOUND_CHAT_ROOM));
        validateParticipant(room, userId);
        return room;
    }

    private void validateParticipant(ChatRoom room, Long userId) {
        if (!room.isParticipant(userId)) {
            throw new BaseException(ResponseCode.CHAT_ROOM_ACCESS_DENIED);
        }
    }
}
