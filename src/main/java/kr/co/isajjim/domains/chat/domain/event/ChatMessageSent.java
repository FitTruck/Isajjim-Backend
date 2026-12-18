package kr.co.isajjim.domains.chat.domain.event;

import kr.co.isajjim.domains.chat.application.dto.response.ChatMessageResponse;
import kr.co.isajjim.domains.chat.application.dto.response.ChatRoomUpdateEvent;

public record ChatMessageSent(ChatMessageResponse message, Long recipientId,
                              ChatRoomUpdateEvent senderView, ChatRoomUpdateEvent recipientView) {
}
