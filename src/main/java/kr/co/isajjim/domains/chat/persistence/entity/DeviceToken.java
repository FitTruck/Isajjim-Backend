package kr.co.isajjim.domains.chat.persistence.entity;

import jakarta.persistence.*;
import kr.co.isajjim.domains.chat.domain.constant.DeviceType;
import kr.co.isajjim.domains.chat.domain.constant.PushCategory;
import kr.co.isajjim.global.base.entity.BaseEntity;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.ColumnDefault;

@Entity
@Getter
@Table(name = "device_token", indexes = @Index(name = "idx_device_token_user", columnList = "user_id, device_token_id"))
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class DeviceToken extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "device_token_id")
    private Long id;

    @Column(nullable = false)
    private Long userId;

    @Column(nullable = false, unique = true)
    private String token;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private DeviceType deviceType;

    @ColumnDefault("true")
    @Column(nullable = false)
    private boolean chatEnabled;

    @ColumnDefault("true")
    @Column(nullable = false)
    private boolean offerEnabled;

    @ColumnDefault("true")
    @Column(nullable = false)
    private boolean estimateEnabled;

    public void reassign(DeviceToken registered) {
        this.userId = registered.userId;
        this.deviceType = registered.deviceType;
        this.chatEnabled = registered.chatEnabled;
        this.offerEnabled = registered.offerEnabled;
        this.estimateEnabled = registered.estimateEnabled;
    }

    public boolean accepts(PushCategory category) {
        return switch (category) {
            case CHAT -> chatEnabled;
            case OFFER -> offerEnabled;
            case ESTIMATE -> estimateEnabled;
            case ESSENTIAL -> true;
        };
    }

    @Builder
    private DeviceToken(Long userId, String token, DeviceType deviceType,
                        boolean chatEnabled, boolean offerEnabled, boolean estimateEnabled) {
        this.userId = userId;
        this.token = token;
        this.deviceType = deviceType;
        this.chatEnabled = chatEnabled;
        this.offerEnabled = offerEnabled;
        this.estimateEnabled = estimateEnabled;
    }
}
