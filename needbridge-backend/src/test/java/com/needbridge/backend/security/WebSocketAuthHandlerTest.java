package com.needbridge.backend.security;

import com.needbridge.backend.model.Role;
import com.needbridge.backend.model.User;
import com.needbridge.backend.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessagingException;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.MessageBuilder;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;

/** Proves that subscription authorization is enforced on the server. */
class WebSocketAuthHandlerTest {

    private final JwtService jwtService = mock(JwtService.class);
    private final UserRepository userRepository = mock(UserRepository.class);
    private final WebSocketAuthHandler handler = new WebSocketAuthHandler(jwtService, userRepository);

    private User user(String username, Role... roles) {
        return User.builder().username(username).roles(List.of(roles)).build();
    }

    @Test
    void ownUserTopicIsAllowed() {
        assertTrue(handler.isAllowed(user("alice", Role.REQUESTER), "/topic/user/alice"));
    }

    @Test
    void otherUserTopicIsDenied() {
        assertFalse(handler.isAllowed(user("alice", Role.REQUESTER), "/topic/user/bob"));
    }

    @Test
    void adminCanReadAnyUserTopic() {
        assertTrue(handler.isAllowed(user("root", Role.ADMIN), "/topic/user/alice"));
    }

    @Test
    void adminTopicIsAdminOnly() {
        assertFalse(handler.isAllowed(user("alice", Role.REQUESTER), "/topic/admin/events"));
        assertTrue(handler.isAllowed(user("root", Role.ADMIN), "/topic/admin/events"));
    }

    @Test
    void roleTopicNeedsThatRole() {
        assertTrue(handler.isAllowed(user("p", Role.RESOURCE_PROVIDER), "/topic/role/RESOURCE_PROVIDER"));
        assertFalse(handler.isAllowed(user("p", Role.RESOURCE_PROVIDER), "/topic/role/ADMIN"));
        assertFalse(handler.isAllowed(user("p", Role.RESOURCE_PROVIDER), "/topic/role/VOLUNTEER"));
    }

    @Test
    void publicTopicIsOpenToSignedInUsersOnly() {
        assertTrue(handler.isAllowed(user("alice", Role.REQUESTER), "/topic/public/updates"));
        assertFalse(handler.isAllowed(null, "/topic/public/updates"));
    }

    @Test
    void unknownTopicIsDenied() {
        assertFalse(handler.isAllowed(user("alice", Role.REQUESTER), "/topic/allocations"));
    }

    @Test
    void connectWithoutTokenIsRejected() {
        StompHeaderAccessor accessor = StompHeaderAccessor.create(StompCommand.CONNECT);
        accessor.setSessionId("s1");
        Message<byte[]> message = MessageBuilder.createMessage(new byte[0], accessor.getMessageHeaders());
        assertThrows(MessagingException.class, () -> handler.preSend(message, null));
    }

    @Test
    void subscribeWithoutAuthenticationIsDropped() {
        StompHeaderAccessor accessor = StompHeaderAccessor.create(StompCommand.SUBSCRIBE);
        accessor.setSessionId("unknown");
        accessor.setDestination("/topic/user/alice");
        Message<byte[]> message = MessageBuilder.createMessage(new byte[0], accessor.getMessageHeaders());
        assertNull(handler.preSend(message, null));
    }
}
