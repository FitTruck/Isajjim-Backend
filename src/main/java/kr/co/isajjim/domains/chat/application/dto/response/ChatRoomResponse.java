package kr.co.isajjim.domains.chat.application.dto.response;

import kr.co.isajjim.domains.chat.persistence.entity.ChatRoom;
import kr.co.isajjim.domains.user.persistence.repository.UserProfile;

import java.time.LocalDateTime;

public record ChatRoomResponse(
        Long roomId,
        Long creatorId,
        Long targetId,
        ParticipantInfo target,
        String lastMessageContent,
        LocalDateTime lastMessageAt,
        int unreadCount
) {
    public record ParticipantInfo(String name, String profileImageUrl) {}

    public ChatRoomResponse(Long id, Long creatorId, Long targetId, String name, String profileImageUrl,
                            String content, LocalDateTime time, int unread) {
        this(id, creatorId, targetId, new ParticipantInfo(name, profileImageUrl), content, time, unread);
    }

    public static ChatRoomResponse of(ChatRoom room, Long myId, UserProfile target) {
        return new ChatRoomResponse(
                room.getId(), room.getCreatorId(), room.getTargetId(), target.name(), target.profileImageUrl(),
                room.getLastMessageContent(), room.getLastMessageAt(), room.getUnreadCountFor(myId));
    }
}
