package com.ac.backend;
import com.ac.backend.telemetry.TelemetryEvent;
import com.ac.backend.telemetry.TelemetryPublisher;
import java.time.Instant;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.*;
import org.springframework.web.socket.handler.TextWebSocketHandler;
import org.springframework.web.util.UriComponentsBuilder;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

@Component
public class ChatWebSocketHandler extends TextWebSocketHandler {

    private final JwtDecoder jwtDecoder;
    private final String issuer;
    private final ObjectMapper mapper = new ObjectMapper();

    private final Map<String, List<WebSocketSession>> sessionsByRoom = new ConcurrentHashMap<>();
    private final Map<String, List<Map<String, Object>>> messagesByRoom = new ConcurrentHashMap<>();
private final TelemetryPublisher telemetry;
    public ChatWebSocketHandler(JwtDecoder jwtDecoder,TelemetryPublisher telemetry, @Value("${ac.issuer}") String issuer) {
	this.telemetry = telemetry;
	this.jwtDecoder = jwtDecoder;
        this.issuer = issuer;
    }

    @Override
    public void afterConnectionEstablished(WebSocketSession session) throws Exception {
        String roomId = (String) session.getAttributes().get("roomId");
        String token = session.getUri() != null
                ? UriComponentsBuilder.fromUri(session.getUri()).build().getQueryParams().getFirst("token")
                : null;
        if (token == null) {
            session.close(CloseStatus.POLICY_VIOLATION.withReason("missing token"));
            return;
        }
        Jwt jwt;
        try {
            jwt = jwtDecoder.decode(token);
            if (!issuer.equals(jwt.getIssuer().toString())) {
                session.close(CloseStatus.POLICY_VIOLATION.withReason("bad issuer"));
                return;
            }
        } catch (Exception e) {
            session.close(CloseStatus.POLICY_VIOLATION.withReason("bad token"));
            return;
        }

        session.getAttributes().put("sub", jwt.getSubject());
        session.getAttributes().put("email", jwt.getClaimAsString("email"));
        String name = jwt.getClaimAsString("preferred_username");
        if (name == null) name = jwt.getClaimAsString("email");
        session.getAttributes().put("displayName", name);
        //List<String> roles = jwt.getClaimAsStringList("realm_access.roles");
        Map<String, Object> realmAccess = jwt.getClaimAsMap("realm_access");
	List<String> roles = List.of();
	if (realmAccess != null && realmAccess.get("roles") instanceof List<?> raw) {
	    roles = raw.stream().map(Object::toString).toList();
	}
	String role = "VIEWER";
        if (roles != null) {
            if (roles.contains("OWNER")) role = "OWNER";
            else if (roles.contains("EDITOR")) role = "EDITOR";
        }
        session.getAttributes().put("role", role);

        sessionsByRoom.computeIfAbsent(roomId, k -> new CopyOnWriteArrayList<>()).add(session);

        // Send history
        Map<String, Object> history = new LinkedHashMap<>();
        history.put("op", "chat.history");
        history.put("roomId", roomId);
        history.put("ts", System.currentTimeMillis());
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("messages", messagesByRoom.getOrDefault(roomId, List.of()));
        history.put("payload", payload);
        session.sendMessage(new TextMessage(mapper.writeValueAsString(history)));
    }

    @Override
    protected void handleTextMessage(WebSocketSession session, TextMessage message) throws Exception {
        String roomId = (String) session.getAttributes().get("roomId");
        JsonNode node = mapper.readTree(message.getPayload());
        if (!"chat.message".equals(node.path("op").asText())) return;
        String body = node.path("payload").path("body").asText("");
        if (body.isBlank() || body.length() > 4000) return;

        Map<String, Object> sender = new LinkedHashMap<>();
        sender.put("sub", session.getAttributes().get("sub"));
        sender.put("email", session.getAttributes().get("email"));
        sender.put("displayName", session.getAttributes().get("displayName"));
        sender.put("role", session.getAttributes().get("role"));

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("id", "m-" + UUID.randomUUID().toString().substring(0, 8));
        payload.put("sender", sender);
        payload.put("body", body);
        payload.put("ts", System.currentTimeMillis());

        Map<String, Object> envelope = new LinkedHashMap<>();
        envelope.put("op", "chat.message");
        envelope.put("roomId", roomId);
        envelope.put("ts", System.currentTimeMillis());
        envelope.put("payload", payload);

        messagesByRoom.computeIfAbsent(roomId, k -> new CopyOnWriteArrayList<>()).add(payload);
	telemetry.publish(new TelemetryEvent(
		UUID.randomUUID().toString(),
		"chat.message",
		roomId,
		(String) session.getAttributes().get("email"),
		Instant.now(),
		Map.of("messageId", payload.get("id"))
	));
        String json = mapper.writeValueAsString(envelope);
        for (WebSocketSession s : sessionsByRoom.getOrDefault(roomId, List.of())) {
            if (s.isOpen()) {
                try { s.sendMessage(new TextMessage(json)); } catch (Exception ignored) {}
            }
        }
    }

    @Override
    public void afterConnectionClosed(WebSocketSession session, CloseStatus status) {
        String roomId = (String) session.getAttributes().get("roomId");
        if (roomId != null) {
            List<WebSocketSession> list = sessionsByRoom.get(roomId);
            if (list != null) list.remove(session);
        }
    }
}
