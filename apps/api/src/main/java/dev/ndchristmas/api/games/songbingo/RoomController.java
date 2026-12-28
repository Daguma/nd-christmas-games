package dev.ndchristmas.api.games.songbingo;

import jakarta.servlet.http.HttpServletRequest;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.CookieValue;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

@RestController
@RequestMapping(RoomController.PATH)
class RoomController {

    static final String PATH = "/api/song-bingo/rooms";
    private static final String COOKIE = "song-bingo";

    record NameRequest(String name) {
    }

    private final RoomRegistry rooms;
    private final JoinAttemptLimiter limiter;

    private final RoomStreams streams;

    RoomController(RoomRegistry rooms, JoinAttemptLimiter limiter, RoomStreams streams) {
        this.streams = streams;
        this.rooms = rooms;
        this.limiter = limiter;
    }

    @PostMapping
    ResponseEntity<RoomView> create(@RequestBody NameRequest request) {
        Room room = rooms.create(request.name());
        return joined(room, room.participants().getFirst());
    }

    @PostMapping("/{code}/participants")
    ResponseEntity<RoomView> join(@PathVariable String code, @RequestBody NameRequest request,
            HttpServletRequest http) {
        String address = http.getRemoteAddr();
        if (limiter.isBlocked(address)) {
            throw RoomException.tooManyAttempts();
        }
        Room room;
        try {
            room = rooms.find(code);
        } catch (RoomException notFound) {
            limiter.recordFailure(address);
            throw notFound;
        }
        Room.Participant participant = room.join(request.name());
        streams.publish(room);
        return joined(room, participant);
    }

    @GetMapping(path = "/{code}/events", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    SseEmitter watch(@PathVariable String code, @CookieValue(name = COOKIE, required = false) String token) {
        // A missing room and a stranger get the same answer: this lookup is not throttled, so it
        // must not tell anyone which codes exist.
        Room room;
        try {
            room = rooms.find(code);
        } catch (RoomException notFound) {
            throw RoomException.notInRoom();
        }
        return streams.subscribe(room, room.participant(token).orElseThrow(RoomException::notInRoom));
    }

    @ExceptionHandler
    ResponseEntity<ProblemDetail> rejected(RoomException exception) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(exception.status(), exception.getMessage());
        problem.setProperty("reason", exception.reason());
        // Set explicitly: the event stream only accepts text/event-stream, and errors are still JSON.
        return ResponseEntity.status(exception.status()).contentType(MediaType.APPLICATION_PROBLEM_JSON).body(problem);
    }

    private static ResponseEntity<RoomView> joined(Room room, Room.Participant you) {
        // A session cookie scoped to this room. Not Secure: the game is played over plain HTTP at home.
        ResponseCookie cookie = ResponseCookie.from(COOKIE, you.token())
            .path(PATH + "/" + room.code())
            .httpOnly(true)
            .sameSite("Strict")
            .build();
        return ResponseEntity.status(HttpStatus.CREATED)
            .header(HttpHeaders.SET_COOKIE, cookie.toString())
            .body(RoomView.of(room, you));
    }
}
