package kr.co.isajjim.domains.chat.application.listener;

import kr.co.isajjim.domains.chat.domain.event.ChatMessageSent;
import kr.co.isajjim.domains.chat.domain.service.FcmNotificationService;
import lombok.RequiredArgsConstructor;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

@Component
@RequiredArgsConstructor
public class ChatMessageListener {

    private final SimpMessagingTemplate messaging;
    private final FcmNotificationService notifications;

    @TransactionalEventListener
    public void broadcast(ChatMessageSent event) {
        var message = event.message();
        messaging.convertAndSend("/sub/chat/rooms/" + message.roomId(), message);
        messaging.convertAndSend("/sub/user/" + message.senderId(), event.senderView());
        messaging.convertAndSend("/sub/user/" + event.recipientId(), event.recipientView());
    }

    @Async("taskExecutor")
    @TransactionalEventListener
    public void push(ChatMessageSent event) {
        notifications.sendMessageNotification(event.recipientId(), event.message(),
                event.senderView().myRole(), event.recipientView().myRole());
    }
}
