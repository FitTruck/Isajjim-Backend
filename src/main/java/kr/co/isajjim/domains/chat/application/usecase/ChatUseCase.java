package kr.co.isajjim.domains.chat.application.usecase;

import kr.co.isajjim.domains.chat.application.dto.response.ChatMessagePageResponse;
import kr.co.isajjim.domains.chat.application.dto.response.ChatQuoteResponse;
import kr.co.isajjim.domains.chat.application.dto.response.ChatRoomResponse;
import kr.co.isajjim.domains.chat.domain.constant.ChatRole;
import kr.co.isajjim.domains.chat.domain.service.ChatService;
import kr.co.isajjim.domains.chat.persistence.entity.ChatRoom;
import kr.co.isajjim.domains.quote.domain.constant.PartnerQuoteStatus;
import kr.co.isajjim.domains.quote.domain.service.QuoteService;
import kr.co.isajjim.domains.quote.persistence.entity.PartnerQuote;
import kr.co.isajjim.domains.user.domain.service.PartnerProfileService;
import kr.co.isajjim.domains.user.domain.service.UserService;
import kr.co.isajjim.global.annotation.UseCase;
import kr.co.isajjim.global.common.ResponseCode;
import kr.co.isajjim.global.exception.BaseException;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.transaction.annotation.Transactional;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.BinaryOperator;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

@UseCase
@RequiredArgsConstructor
public class ChatUseCase {

    // 예약된 견적을 먼저 고르고 마감된 견적은 맨 뒤로 둔다. 나머지는 최근 순이다.
    private static final Comparator<PartnerQuote> MOST_RELEVANT = Comparator
            .comparing((PartnerQuote quote) -> quote.getStatus() == PartnerQuoteStatus.SELECTED)
            .thenComparing(quote -> quote.getStatus() != PartnerQuoteStatus.CLOSED)
            .thenComparing(PartnerQuote::getId);

    private record QuoteKey(Long partnerId, Long customerId) {
        static QuoteKey of(PartnerQuote quote) {
            return new QuoteKey(quote.getPartnerId(), quote.getQuoteRequest().getCustomerId());
        }
    }

    private final ChatService chatService;
    private final UserService userService;
    private final PartnerProfileService partnerProfileService;
    private final QuoteService quoteService;

    @Transactional
    public ChatRoomResponse getOrCreateRoom(Long myId, Long targetId) {
        if (targetId == null || targetId <= 0 || myId.equals(targetId)) {
            throw new BaseException(ResponseCode.INVALID_METHOD_ARGUMENT);
        }
        // 서로 반대 방향에서 동시에 열어도 한 방만 생성하도록 두 사용자를 ID 순서로 잠근다.
        userService.lockChatParticipants(myId, targetId);
        Optional<PartnerQuote> quote = quoteService.getSentQuotesBetween(myId, List.of(targetId)).stream()
                .max(MOST_RELEVANT);
        Set<Long> partnerIds = partnerProfileService.getApprovedUserIds(List.of(myId, targetId));
        if (chatService.findRoom(myId, targetId).isEmpty()) {
            validateCanStart(myId, targetId, partnerIds, quote);
        }
        ChatRoom room = chatService.getOrCreateRoom(myId, targetId);
        if (quote.isPresent()) {
            assignPartner(quote.get().getPartnerId(), myId, targetId);
        } else if (room.getPartnerId() == null) {
            // 견적을 받기 전에 문의한 경우. 둘 다 업체이면 문의를 받은 쪽을 업체로 본다.
            Stream.of(targetId, myId).filter(partnerIds::contains).findFirst()
                    .ifPresent(partnerId -> assignPartner(partnerId, myId, targetId));
        }
        return withQuotes(List.of(chatService.getChatRoom(room.getId(), myId)), myId).get(0);
    }

    // role을 주면 그 역할로 참여한 방만 돌려준다. 고객 앱과 업체 앱의 목록을 나눌 때 쓴다.
    @Transactional(readOnly = true)
    public List<ChatRoomResponse> getChatRooms(Long myId, ChatRole role) {
        List<ChatRoomResponse> rooms = chatService.getChatRooms(myId).stream()
                .filter(room -> role == null || room.myRole() == role)
                .toList();
        return withQuotes(rooms, myId);
    }

    @Transactional(readOnly = true)
    public ChatRoomResponse getChatRoom(Long roomId, Long myId) {
        return withQuotes(List.of(chatService.getChatRoom(roomId, myId)), myId).get(0);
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

    public void updateBlocked(Long roomId, Long userId, boolean blocked) {
        chatService.updateBlocked(roomId, userId, blocked);
    }

    // 업체는 견적을 보낸 고객에게만 먼저 말을 걸 수 있다.
    private static void validateCanStart(Long myId, Long targetId, Set<Long> partnerIds, Optional<PartnerQuote> quote) {
        boolean contactingPartner = partnerIds.contains(targetId);
        boolean quoted = quote.filter(sent -> sent.getStatus() != PartnerQuoteStatus.CLOSED).isPresent();
        if (partnerIds.contains(myId) && !contactingPartner && !quoted) {
            throw new BaseException(ResponseCode.CHAT_REQUIRES_QUOTE);
        }
    }

    private List<ChatRoomResponse> withQuotes(List<ChatRoomResponse> rooms, Long myId) {
        if (rooms.isEmpty()) {
            return rooms;
        }
        List<Long> others = rooms.stream().map(room -> otherId(room, myId)).toList();
        Map<QuoteKey, PartnerQuote> quotes = quoteService.getSentQuotesBetween(myId, others).stream()
                .collect(Collectors.toMap(QuoteKey::of, Function.identity(), BinaryOperator.maxBy(MOST_RELEVANT)));
        return rooms.stream().map(room -> {
            Long otherId = otherId(room, myId);
            PartnerQuote quote = quotes.get(room.myRole() == ChatRole.PARTNER
                    ? new QuoteKey(myId, otherId) : new QuoteKey(otherId, myId));
            return quote == null ? room : room.withQuote(ChatQuoteResponse.from(quote));
        }).toList();
    }

    private void assignPartner(Long partnerId, Long myId, Long targetId) {
        chatService.assignPartner(partnerId, partnerId.equals(myId) ? targetId : myId);
    }

    private static Long otherId(ChatRoomResponse room, Long myId) {
        return room.creatorId().equals(myId) ? room.targetId() : room.creatorId();
    }
}
