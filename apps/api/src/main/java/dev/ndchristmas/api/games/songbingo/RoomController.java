package dev.ndchristmas.api.games.songbingo;

import java.util.List;

import jakarta.servlet.http.HttpServletRequest;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(RoomController.PATH)
class RoomController {

    static final String PATH = "/api/song-bingo/rooms";
    private static final String COOKIE = "song-bingo";

    record NameRequest(String name) {
    }

    record ParticipantView(String name, boolean host) {

        static ParticipantView of(Room.Participant participant) {
            return new ParticipantView(participant.name(), participant.host());
        }
    }

    record RoomView(String code, ParticipantView you, List<ParticipantView> participants) {
    }

    private final RoomRegistry rooms;
    private final JoinAttemptLimiter limiter;

    RoomController(RoomRegistry rooms, JoinAttemptLimiter limiter) {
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
        return joined(room, room.join(request.name()));
    }

    @ExceptionHandler
    ProblemDetail rejected(RoomException exception) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(exception.status(), exception.getMessage());
        problem.setProperty("reason", exception.reason());
        return problem;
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
            .body(new RoomView(room.code(), ParticipantView.of(you),
                room.participants().stream().map(ParticipantView::of).toList()));
    }
}
