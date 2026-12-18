package kr.co.isajjim.global.config.websocket;

import com.google.firebase.FirebaseApp;
import com.google.genai.Client;
import kr.co.isajjim.domains.chat.application.dto.request.ChatMessageRequest;
import kr.co.isajjim.domains.chat.domain.constant.MessageType;
import kr.co.isajjim.domains.chat.domain.service.ChatService;
import kr.co.isajjim.domains.chat.persistence.repository.ChatMessageRepository;
import kr.co.isajjim.domains.chat.persistence.repository.ChatRoomRepository;
import kr.co.isajjim.domains.refreshtoken.domain.service.RefreshTokenService;
import kr.co.isajjim.domains.user.domain.constant.Role;
import kr.co.isajjim.domains.user.domain.constant.UserStatus;
import kr.co.isajjim.domains.user.persistence.entity.UserEntity;
import kr.co.isajjim.domains.user.persistence.repository.UserRepository;
import kr.co.isajjim.global.security.constant.SocialProvider;
import kr.co.isajjim.global.security.token.JwtProvider;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.messaging.simp.user.SimpUserRegistry;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.WebSocket;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.UUID;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
class ChatSocketIntegrationTest {

    @LocalServerPort private int port;
    @Autowired private JwtProvider jwt;
    @Autowired private UserRepository users;
    @Autowired private ChatRoomRepository rooms;
    @Autowired private ChatMessageRepository messages;
    @Autowired private ChatService chat;
    @Autowired private SimpUserRegistry connected;
    @MockitoBean private RefreshTokenService sessions;
    @MockitoBean private FirebaseApp firebase;
    @MockitoBean private Client gemini;

    @DisplayName("채팅방 참여자가 메시지를 보내면 저장이 확정된 뒤 구독자에게 전달된다.")
    @Test
    void participantCanSubscribeSendAndReceiveAfterCommit() throws Exception {
        Long sender = createUser();
        Long recipient = createUser();
        long roomId = chat.getOrCreateRoom(sender, recipient).getId();
        String destination = "/sub/chat/rooms/" + roomId;
        try (Socket socket = connect(sender)) {
            socket.send("SUBSCRIBE\nid:room\ndestination:" + destination + "\n\n");
            await().atMost(Duration.ofSeconds(5)).until(() ->
                    !connected.findSubscriptions(sub -> destination.equals(sub.getDestination())).isEmpty());
            socket.send("SEND\ndestination:/pub/chat/rooms/" + roomId +
                    "/messages\ncontent-type:application/json\n\n{\"content\":\"안녕하세요\",\"type\":\"TEXT\"}");
            assertThat(socket.next()).startsWith("MESSAGE").contains("안녕하세요").contains("\"senderId\":" + sender);
            assertThat(messages.count()).isPositive();
            assertThat(rooms.findById(roomId).orElseThrow().getUnreadCountFor(recipient)).isOne();
        }
    }

    @DisplayName("로그인한 사용자도 참여하지 않은 채팅방이나 다른 사용자의 알림은 구독할 수 없다.")
    @Test
    void authenticatedOutsiderCannotSubscribeToAnotherRoomOrPersonalFeed() throws Exception {
        Long user = createUser();
        Long other = createUser();
        long room = chat.getOrCreateRoom(other, createUser()).getId();
        for (String path : new String[]{"/sub/user/" + other, "/sub/chat/rooms/" + room, "/sub/**"}) {
            try (Socket socket = connect(user)) {
                socket.send("SUBSCRIBE\nid:denied\ndestination:" + path + "\n\n");
                assertThat(socket.next()).matches(frame -> frame.startsWith("ERROR") || frame.equals("CLOSED"));
                assertThat(connected.findSubscriptions(s -> path.equals(s.getDestination()))).isEmpty();
            }
        }
    }

    @DisplayName("로그아웃하면 구독만 하던 채팅 연결도 끊긴다.")
    @Test
    void logoutAlsoStopsPassiveSubscribers() throws Exception {
        Long sender = createUser();
        Long recipient = createUser();
        long room = chat.getOrCreateRoom(sender, recipient).getId();
        String destination = "/sub/user/" + recipient;
        try (Socket socket = connect(recipient)) {
            socket.send("SUBSCRIBE\nid:own\ndestination:" + destination + "\n\n");
            await().atMost(Duration.ofSeconds(5)).until(() ->
                    !connected.findSubscriptions(s -> destination.equals(s.getDestination())).isEmpty());
            when(sessions.isActive(eq(recipient), anyString())).thenReturn(false);
            chat.sendMessage(room, sender, new ChatMessageRequest("private", MessageType.TEXT));
            assertThat(socket.next()).isEqualTo("CLOSED");
        }
    }

    private Long createUser() {
        var user = UserEntity.socialSignup("tester", "member@example.org", SocialProvider.GOOGLE,
                UUID.randomUUID().toString(), UserStatus.ACTIVE);
        return users.save(user).getId();
    }

    private Socket connect(Long userId) throws InterruptedException {
        when(sessions.isActive(eq(userId), anyString())).thenReturn(true);
        String access = jwt.issueToken(userId, Role.USER).accessToken();
        Socket socket = new Socket();
        socket.client = HttpClient.newHttpClient().newWebSocketBuilder()
                .connectTimeout(Duration.ofSeconds(5)).subprotocols("v12.stomp")
                .header("Origin", "http://localhost:8081")
                .buildAsync(URI.create("ws://127.0.0.1:" + port + "/ws/chat"), socket).join();
        socket.send("CONNECT\naccept-version:1.2\nhost:localhost\nAuthorization:Bearer " + access + "\n\n");
        assertThat(socket.next()).startsWith("CONNECTED");
        return socket;
    }

    private static final class Socket implements WebSocket.Listener, AutoCloseable {
        private final BlockingQueue<String> frames = new LinkedBlockingQueue<>();
        private WebSocket client;

        void send(String frame) {
            client.sendText(frame + "\0", true).join();
        }

        String next() throws InterruptedException {
            return frames.poll(5, TimeUnit.SECONDS);
        }

        @Override
        public CompletionStage<?> onText(WebSocket webSocket, CharSequence data, boolean last) {
            frames.add(data.toString());
            webSocket.request(1);
            return null;
        }

        @Override
        public CompletionStage<?> onBinary(WebSocket webSocket, ByteBuffer data, boolean last) {
            return onText(webSocket, StandardCharsets.UTF_8.decode(data), last);
        }

        @Override
        public CompletionStage<?> onClose(WebSocket webSocket, int statusCode, String reason) {
            frames.add("CLOSED");
            return null;
        }

        @Override
        public void close() {
            client.abort();
        }
    }
}
