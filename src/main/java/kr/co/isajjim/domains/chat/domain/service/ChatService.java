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
import kr.co.isajjim.domains.quote.domain.service.QuoteService;
import kr.co.isajjim.global.common.ResponseCode;
import kr.co.isajjim.global.exception.BaseException;
import kr.co.isajjim.global.utils.ContactMasker;
import kr.co.isajjim.infra.s3.domain.constant.S3Folder;
import kr.co.isajjim.infra.s3.domain.service.S3Service;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Slice;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ChatService {

    private final ChatRoomRepository chatRoomRepository;
    private final ChatMessageRepository chatMessageRepository;
    private final ApplicationEventPublisher events;
    private final S3Service s3Service;
    private final QuoteService quoteService;

    @Transactional
    public void sendMessage(Long roomId, Long senderId, ChatMessageRequest request) {
        if (request.type() == MessageType.IMAGE) {
            s3Service.validateFileUrl(request.content(), S3Folder.CHAT, senderId);
        }
        ChatRoom room = getRoomForUpdate(roomId, senderId);
        if (room.isBlocked()) {
            throw new BaseException(ResponseCode.CHAT_BLOCKED);
        }
        String content = visibleContent(room, senderId, request);
        ChatMessage message = chatMessageRepository.save(
                ChatMessage.create(room, senderId, content, request.type()));
        room.updateLastMessage(request.type() == MessageType.IMAGE ? MessageType.IMAGE.label : content);
        room.incrementUnreadCount(senderId);

        Long recipientId = room.getRecipientId(senderId);
        events.publishEvent(new ChatMessageSent(ChatMessageResponse.from(message), recipientId,
                ChatRoomUpdateEvent.of(room, senderId), ChatRoomUpdateEvent.of(room, recipientId)));
    }

    public Optional<ChatRoom> findRoom(Long myId, Long targetId) {
        return chatRoomRepository.findByParticipants(myId, targetId);
    }

    @Transactional
    public ChatRoom getOrCreateRoom(Long myId, Long targetId) {
        return findRoom(myId, targetId)
                .orElseGet(() -> chatRoomRepository.save(ChatRoom.create(myId, targetId)));
    }

    // 엔티티로 고치면 동시에 온 메시지의 안읽음 수까지 되돌릴 수 있어 업체만 갱신한다.
    @Transactional
    public void assignPartner(Long partnerId, Long customerId) {
        chatRoomRepository.assignPartner(partnerId, customerId);
    }

    public List<ChatRoomResponse> getChatRooms(Long userId) {
        return chatRoomRepository.findViewsByParticipant(userId, null);
    }

    public ChatRoomResponse getChatRoom(Long roomId, Long userId) {
        return chatRoomRepository.findViewsByParticipant(userId, roomId).stream().findFirst()
                .orElseThrow(() -> new BaseException(ResponseCode.NOT_FOUND_CHAT_ROOM));
    }

    public Slice<ChatMessage> getMessages(Long roomId, Long userId, Pageable pageable) {
        ChatRoom room = chatRoomRepository.findById(roomId)
                .orElseThrow(() -> new BaseException(ResponseCode.NOT_FOUND_CHAT_ROOM));
        validateParticipant(room, userId);
        return chatMessageRepository.findByChatRoomIdOrderByCreatedDateDescIdDesc(roomId, pageable);
    }

    @Transactional
    public void markAsRead(Long roomId, Long userId) {
        getRoomForUpdate(roomId, userId).resetUnreadCount(userId);
    }

    @Transactional
    public void updateBlocked(Long roomId, Long userId, boolean blocked) {
        getRoomForUpdate(roomId, userId).updateBlocked(userId, blocked);
    }

    // 업체와 고객은 예약된 동안에만 연락처를 주고받을 수 있다.
    private String visibleContent(ChatRoom room, Long senderId, ChatMessageRequest request) {
        Long partnerId = room.getPartnerId();
        if (request.type() != MessageType.TEXT || partnerId == null) {
            return request.content();
        }
        Long customerId = partnerId.equals(senderId) ? room.getRecipientId(senderId) : senderId;
        return quoteService.isReserved(partnerId, customerId)
                ? request.content() : ContactMasker.mask(request.content());
    }

    @Transactional
    public ChatRoom getRoomForUpdate(Long id, Long userId) {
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
