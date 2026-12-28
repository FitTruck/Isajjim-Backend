package kr.co.isajjim.domains.notification.persistence.entity;

import jakarta.persistence.*;
import kr.co.isajjim.domains.notification.domain.constant.NotificationTarget;
import kr.co.isajjim.global.base.entity.BaseEntity;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Getter
@Table(name = "user_notification", indexes = {
        @Index(name = "idx_user_notification_recipient", columnList = "recipient_id, target, notification_id"),
        @Index(name = "idx_user_notification_created", columnList = "created_date")
})
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class UserNotification extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "notification_id")
    private Long id;

    @Column(nullable = false)
    private Long recipientId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private NotificationTarget target;

    // 종류가 늘어도 테이블을 바꾸지 않도록 문자열로 저장한다.
    @Column(nullable = false, length = 50)
    private String type;

    @Column(nullable = false, length = 100)
    private String title;

    // 길이 제한이 없는 반려 사유가 들어간다.
    @Column(nullable = false, columnDefinition = "TEXT")
    private String body;

    // 눌렀을 때 열 견적 요청. 견적 알림이 아니면 null.
    private Long quoteRequestId;

    @Column(name = "is_read", nullable = false)
    private boolean read;

    @Builder
    private UserNotification(Long recipientId, NotificationTarget target, String type, String title, String body,
                             Long quoteRequestId) {
        this.recipientId = recipientId;
        this.target = target;
        this.type = type;
        this.title = title;
        this.body = body;
        this.quoteRequestId = quoteRequestId;
    }
}
