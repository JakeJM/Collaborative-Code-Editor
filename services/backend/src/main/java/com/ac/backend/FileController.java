package com.ac.backend;
import com.ac.backend.telemetry.TelemetryEvent;
import com.ac.backend.telemetry.TelemetryPublisher;
import java.util.Map;
import java.util.UUID;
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
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Stream;

@RestController
@RequestMapping("/api/files/rooms/{roomId}")
public class FileController {

    private final RoomStore store;
    private final Path dataDir;
private final TelemetryPublisher telemetry;
    public FileController(RoomStore store, TelemetryPublisher telemetry,@Value("${ac.data-dir:/data}") String dataDir) {
        this.store = store;
	this.telemetry = telemetry;
        this.dataDir = Path.of(dataDir);
    }

    private RoomStore.Room requireRoom(String roomId) {
        RoomStore.Room r = store.get(roomId);
        if (r == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "room not found");
        }
        return r;
    }

    private String callerEmail(Jwt jwt) {
        String email = jwt.getClaimAsString("email");
        if (email == null || email.isBlank()) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "token missing email claim");
        }
        return email;
    }

    private Path roomFiles(String roomId) {
        return dataDir.resolve("rooms").resolve(roomId).resolve("files");
    }

    private String stripLeadingSlash(String s) {
        return s.startsWith("/") ? s.substring(1) : s;
    }

    // -------------------- Tree (any member) --------------------

    @GetMapping("/tree")
    public TreeResponse tree(@PathVariable String roomId,
                             @AuthenticationPrincipal Jwt jwt) throws IOException {
        RoomStore.Room r = requireRoom(roomId);
        String email = callerEmail(jwt);
        if (!r.canRead(email)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "not a member");
        }
        Path root = roomFiles(roomId);
        if (!Files.exists(root)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "room files missing");
        }
        Node rootNode = new Node();
        rootNode.name = "/";
        rootNode.path = "";
        rootNode.type = "directory";
        rootNode.children = new ArrayList<>();
        try (Stream<Path> paths = Files.walk(root, 6)) {
            paths.filter(p -> !p.equals(root))
                    .sorted(Comparator.naturalOrder())
                    .forEach(p -> {
                        String rel = root.relativize(p).toString().replace('\\', '/');
                        Node n = new Node();
                        n.name = p.getFileName().toString();
                        n.path = rel;
                        if (Files.isDirectory(p)) {
                            n.type = "directory";
                            n.children = new ArrayList<>();
                        } else {
                            n.type = "file";
                            try { n.size = Files.size(p); } catch (IOException ignored) {}
                        }
                        rootNode.children.add(n);
                    });
        }
        TreeResponse resp = new TreeResponse();
        resp.roomId = roomId;
        resp.root = rootNode;
        return resp;
    }

    // -------------------- Read file (any member) --------------------

    @GetMapping("/files/{*path}")
    public FileContent get(@PathVariable String roomId,
                           @PathVariable String path,
                           @AuthenticationPrincipal Jwt jwt) throws IOException {
        RoomStore.Room r = requireRoom(roomId);
        String email = callerEmail(jwt);
        if (!r.canRead(email)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "not a member");
        }
        Path target = roomFiles(roomId).resolve(stripLeadingSlash(path));
        if (!Files.exists(target) || Files.isDirectory(target)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "file not found");
        }
        FileContent fc = new FileContent();
        fc.path = path;
        fc.content = Files.readString(target);
        fc.lastModified = Files.getLastModifiedTime(target).toInstant();
        return fc;
    }

    // -------------------- Write file (OWNER or EDITOR in this room) --------------------

    @PutMapping("/files/{*path}")
    public FileContent put(@PathVariable String roomId,
                           @PathVariable String path,
                           @RequestBody PutBody body,
                           @AuthenticationPrincipal Jwt jwt) throws IOException {
        RoomStore.Room r = requireRoom(roomId);
        String email = callerEmail(jwt);
        if (!r.canEdit(email)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "your role in this room does not permit editing");
        }
        Path target = roomFiles(roomId).resolve(stripLeadingSlash(path));
        Files.createDirectories(target.getParent());
        Files.writeString(target, body.content());
        FileContent fc = new FileContent();
        fc.path = path;
        fc.content = body.content();
        fc.lastModified = Files.getLastModifiedTime(target).toInstant();
        telemetry.publish(new TelemetryEvent(
		UUID.randomUUID().toString(),
		"file.saved",
		roomId,
		email,
		Instant.now(),
		Map.of("path", path, "size", body.content().length())
	));
	return fc;
    }

    // -------------------- Delete file (OWNER only per FR-AC-002) --------------------

    @DeleteMapping("/files/{*path}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable String roomId,
                       @PathVariable String path,
                       @AuthenticationPrincipal Jwt jwt) throws IOException {
        RoomStore.Room r = requireRoom(roomId);
        String email = callerEmail(jwt);
        if (!r.isOwner(email)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "only the room OWNER can delete files");
        }
        Path target = roomFiles(roomId).resolve(stripLeadingSlash(path));
        Files.deleteIfExists(target);
    }

    // -------------------- DTOs --------------------

    public record PutBody(String content) {}

    public static class TreeResponse {
        public String roomId;
        public Node root;
    }

    public static class Node {
        public String name;
        public String path;
        public String type;
        public Long size;
        public List<Node> children;
    }

    public static class FileContent {
        public String path;
        public String content;
        public Instant lastModified;
    }
}
