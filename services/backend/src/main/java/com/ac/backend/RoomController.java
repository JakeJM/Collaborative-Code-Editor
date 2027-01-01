package com.ac.backend;
import com.ac.backend.telemetry.TelemetryEvent;
import com.ac.backend.telemetry.TelemetryPublisher;
import java.util.Map;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/rooms")
public class RoomController {

    private final RoomStore store;
    private final Path dataDir;
	private final TelemetryPublisher telemetry;
    public RoomController(RoomStore store, TelemetryPublisher telemetry, @Value("${ac.data-dir:/data}") String dataDir) {
        this.store = store;
    	this.telemetry = telemetry;
        this.dataDir = Path.of(dataDir);
    }

    private String callerEmail(Jwt jwt) {
        String email = jwt.getClaimAsString("email");
        if (email == null || email.isBlank()) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "token missing email claim");
        }
        return email;
    }

    // -------------------- Create --------------------

    @PostMapping
    public RoomStore.Room create(@RequestBody CreateRoomRequest req,
                                 @AuthenticationPrincipal Jwt jwt) throws IOException {
        if (req.name() == null || req.name().isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "name required");
        }
        String email = callerEmail(jwt);

        RoomStore.Room room = new RoomStore.Room();
        room.id = UUID.randomUUID().toString();
        room.name = req.name().trim();
        room.ownerSub = jwt.getSubject();
        room.ownerEmail = email;
        room.createdAt = Instant.now();
        room.roomCode = store.generateUniqueCode();
        room.memberRoles.put(email, "OWNER");
        store.put(room);
	telemetry.publish(new TelemetryEvent(
		UUID.randomUUID().toString(),
		"room.created",
		room.id,
		email,
		Instant.now(),
		Map.of("name", room.name, "roomCode", room.roomCode)
	));
        // Seed storage + main.py
        Path filesDir = dataDir.resolve("rooms").resolve(room.id).resolve("files");
        Files.createDirectories(filesDir);
        Path mainPy = filesDir.resolve("main.py");
        if (!Files.exists(mainPy)) {
            Files.writeString(mainPy, "# Write Python here\nprint('hello from " + email + "')\n");
        }
        return room;
    }

    // -------------------- List (filtered by membership) --------------------

    @GetMapping
    public List<RoomStore.Room> list(@AuthenticationPrincipal Jwt jwt) {
        String email = callerEmail(jwt);
        return store.all().values().stream()
                .filter(r -> r.canRead(email))
                .toList();
    }

    // -------------------- Get (access-checked) --------------------

    @GetMapping("/{id}")
    public RoomStore.Room get(@PathVariable String id, @AuthenticationPrincipal Jwt jwt) {
        RoomStore.Room r = store.get(id);
        if (r == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "room not found");
        }
        String email = callerEmail(jwt);
        if (!r.canRead(email)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "you are not a member of this room");
        }
        return r;
    }

    // -------------------- Invite (owner only) --------------------

    @PostMapping("/{id}/invites")
    public InviteResponse invite(@PathVariable String id,
                                 @RequestBody InviteRequest req,
                                 @AuthenticationPrincipal Jwt jwt) {
        RoomStore.Room r = store.get(id);
        if (r == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "room not found");
        }
        String caller = callerEmail(jwt);
        if (!r.isOwner(caller)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "only the room OWNER can invite");
        }
        if (req.email() == null || req.email().isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "email required");
        }
        String role = req.role() == null ? "EDITOR" : req.role().toUpperCase();
        if (!role.equals("EDITOR") && !role.equals("VIEWER")) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "role must be EDITOR or VIEWER");
        }
        // Owner cannot be changed via invite
        String existing = r.roleOf(req.email());
        if ("OWNER".equals(existing)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "email is already the OWNER of this room");
        }
        r.memberRoles.put(req.email(), role);
        return new InviteResponse(req.email(), role);
    }

    // -------------------- Join by code --------------------

    @PostMapping("/join")
    public RoomStore.Room join(@RequestBody JoinRequest req,
                               @AuthenticationPrincipal Jwt jwt) {
        if (req.code() == null || req.code().isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "code required");
        }
        RoomStore.Room r = store.findByCode(req.code().trim());
        if (r == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "invalid room code");
        }
        String email = callerEmail(jwt);
        if (!r.canRead(email)) {
            // Joining by valid code gives EDITOR by default.
            // The owner can downgrade to VIEWER afterward via invite.
            r.memberRoles.put(email, "EDITOR");
        }
        return r;
    }

    // -------------------- Members list (any member can see) --------------------

    @GetMapping("/{id}/members")
    public List<RoomStore.Member> members(@PathVariable String id,
                                          @AuthenticationPrincipal Jwt jwt) {
        RoomStore.Room r = store.get(id);
        if (r == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "room not found");
        }
        String email = callerEmail(jwt);
        if (!r.canRead(email)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "not a member");
        }
        return r.members();
    }

    // -------------------- DTOs --------------------

    public record CreateRoomRequest(String name) {}
    public record InviteRequest(String email, String role) {}
    public record JoinRequest(String code) {}
    public record InviteResponse(String invited, String role) {}
}
