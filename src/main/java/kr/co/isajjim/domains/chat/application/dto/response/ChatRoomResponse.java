package kr.co.isajjim.domains.chat.application.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;
import kr.co.isajjim.domains.chat.domain.constant.ChatRole;
import kr.co.isajjim.global.utils.ContactMasker;

import java.time.LocalDateTime;

public record ChatRoomResponse(
        Long roomId,
        Long creatorId,
        Long targetId,
        @Schema(description = "대화 상대. 업체이면 이름은 업체명입니다.")
        ParticipantInfo target,
        String lastMessageContent,
        LocalDateTime lastMessageAt,
        int unreadCount,
        @Schema(description = "이 채팅방에서 내가 고객인지 업체인지", example = "PARTNER")
        ChatRole myRole,
        @Schema(description = "내가 상대를 차단했는지", example = "false")
        boolean blockedByMe,
        @Schema(description = "두 사람 사이의 견적. 예약된 견적, 마감되지 않은 최근 견적, 마감된 견적 순으로 고르며, 받은 견적이 없으면 null")
        ChatQuoteResponse quote
) {
    public record ParticipantInfo(String name, String profileImageUrl) {}

    public ChatRoomResponse(Long id, Long creatorId, Long targetId, String name, String profileImageUrl,
                            String content, LocalDateTime time, int unread, ChatRole myRole, boolean blockedByMe) {
        this(id, creatorId, targetId, new ParticipantInfo(ContactMasker.mask(name), profileImageUrl), content, time, unread, myRole,
                blockedByMe, null);
    }

    public ChatRoomResponse withQuote(ChatQuoteResponse quote) {
        return new ChatRoomResponse(roomId, creatorId, targetId, target, lastMessageContent, lastMessageAt,
                unreadCount, myRole, blockedByMe, quote);
    }
}
