package com.needbridge.backend.security;

import com.needbridge.backend.model.Role;
import com.needbridge.backend.model.User;
import com.needbridge.backend.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.lang.NonNull;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.MessagingException;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.ChannelInterceptor;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.stereotype.Component;

import java.security.Principal;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Authenticates the STOMP CONNECT frame with the JWT from the Authorization
 * header, then authorizes every SUBSCRIBE destination on the server.
 *
 * Rules:
 * - /topic/public/**          any authenticated user
 * - /topic/user/{username}    that user only (ADMIN may read all)
 * - /topic/role/{ROLE}        a user with that role (ADMIN may read all)
 * - /topic/admin/**           ADMIN only
 * - anything else             denied
 *
 * A denied subscription is dropped and logged. The client never receives
 * events it is not allowed to read, even if it guesses the topic name.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class WebSocketAuthHandler implements ChannelInterceptor {

    private final JwtService jwtService;
    private final UserRepository userRepository;

    /**
     * Session id -> authenticated user, filled on CONNECT.
     * Spring does not always copy the CONNECT principal to later STOMP frames,
     * so the handler keeps its own map and removes it on DISCONNECT.
     */
    private final Map<String, User> sessionUsers = new ConcurrentHashMap<>();

    @Override
    public Message<?> preSend(@NonNull Message<?> message, @NonNull MessageChannel channel) {
        StompHeaderAccessor accessor = StompHeaderAccessor.wrap(message);

        if (StompCommand.CONNECT.equals(accessor.getCommand())) {
            String authHeader = accessor.getFirstNativeHeader("Authorization");
            if (authHeader == null || !authHeader.startsWith("Bearer ")) {
                throw new MessagingException("STOMP CONNECT requires a Bearer token");
            }
            String jwt = authHeader.substring(7);
            try {
                String username = jwtService.extractUsername(jwt);
                User user = username == null ? null : userRepository.findByUsername(username).orElse(null);
                if (user == null || !jwtService.isTokenValid(jwt, user)) {
                    throw new MessagingException("Invalid or expired token");
                }
                accessor.setUser(new UsernamePasswordAuthenticationToken(user, null, user.getAuthorities()));
                if (accessor.getSessionId() != null) {
                    sessionUsers.put(accessor.getSessionId(), user);
                }
            } catch (MessagingException e) {
                throw e;
            } catch (Exception e) {
                throw new MessagingException("Invalid or expired token");
            }
        }

        if (StompCommand.DISCONNECT.equals(accessor.getCommand())) {
            if (accessor.getSessionId() != null) {
                sessionUsers.remove(accessor.getSessionId());
            }
            return message;
        }

        if (StompCommand.SUBSCRIBE.equals(accessor.getCommand())) {
            User user = principalUser(accessor.getUser());
            if (user == null && accessor.getSessionId() != null) {
                user = sessionUsers.get(accessor.getSessionId());
            }
            String destination = accessor.getDestination();
            if (!isAllowed(user, destination)) {
                log.warn("Blocked STOMP subscription: user={} destination={}",
                        user != null ? user.getUsername() : "anonymous", destination);
                return null;
            }
        }

        return message;
    }

    private User principalUser(Principal principal) {
        if (principal instanceof UsernamePasswordAuthenticationToken token
                && token.getPrincipal() instanceof User user) {
            return user;
        }
        return null;
    }

    boolean isAllowed(User user, String destination) {
        if (user == null || destination == null) {
            return false;
        }
        boolean isAdmin = user.getRoles() != null && user.getRoles().contains(Role.ADMIN);

        if (destination.startsWith("/topic/public/")) {
            return true;
        }
        if (destination.startsWith("/topic/admin/")) {
            return isAdmin;
        }
        if (destination.startsWith("/topic/user/")) {
            String target = destination.substring("/topic/user/".length());
            int slash = target.indexOf('/');
            if (slash >= 0) {
                target = target.substring(0, slash);
            }
            return isAdmin || target.equals(user.getUsername());
        }
        if (destination.startsWith("/topic/role/")) {
            String target = destination.substring("/topic/role/".length());
            int slash = target.indexOf('/');
            if (slash >= 0) {
                target = target.substring(0, slash);
            }
            final String roleTarget = target;
            return isAdmin || (user.getRoles() != null
                    && user.getRoles().stream().anyMatch(r -> r.name().equals(roleTarget)));
        }
        return false;
    }
}
