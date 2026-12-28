package dev.ndchristmas.api.games.songbingo;

import java.util.Arrays;
import java.util.List;

import jakarta.servlet.http.HttpServletRequest;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.CookieValue;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

@RestController
@RequestMapping(RoomController.PATH)
class RoomController {

    static final String PATH = "/api/song-bingo/rooms";
    private static final String COOKIE = "song-bingo";

    record NameRequest(String name) {
    }

    record SongsRequest(List<String> songs) {
    }

    record DrawRequest(Integer songId) {
    }

    record CallRequest(String kind) {
    }

    record ConfirmationRequest(Integer callId) {
    }

    private record Seat(Room room, Room.Participant participant) {
    }

    private final RoomRegistry rooms;
    private final JoinAttemptLimiter limiter;

    private final RoomStreams streams;
    private final CardGenerator cards;

    RoomController(RoomRegistry rooms, JoinAttemptLimiter limiter, RoomStreams streams, CardGenerator cards) {
        this.cards = cards;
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
            @CookieValue(name = COOKIE, required = false) String token, HttpServletRequest http) {
        String address = ClientAddress.of(http);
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
        Room.Participant participant = room.join(request.name(), token);
        streams.publish(room);
        return joined(room, participant);
    }

    @GetMapping(path = "/{code}/events", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    SseEmitter watch(@PathVariable String code, @CookieValue(name = COOKIE, required = false) String token) {
        Seat seat = seat(code, token);
        return streams.subscribe(seat.room(), seat.participant());
    }

    @PutMapping("/{code}/songs")
    RoomView saveSongs(@PathVariable String code, @CookieValue(name = COOKIE, required = false) String token,
            @RequestBody SongsRequest request) {
        Seat host = hostSeat(code, token);
        host.room().saveSongs(request.songs());
        return changed(host);
    }

    @PutMapping("/{code}/referee")
    RoomView appointReferee(@PathVariable String code, @CookieValue(name = COOKIE, required = false) String token,
            @RequestBody NameRequest request) {
        Seat host = hostSeat(code, token);
        host.room().appointReferee(request.name());
        return changed(host);
    }

    @PostMapping("/{code}/games")
    @ResponseStatus(HttpStatus.CREATED)
    RoomView start(@PathVariable String code, @CookieValue(name = COOKIE, required = false) String token) {
        Seat host = hostSeat(code, token);
        host.room().start(cards);
        return changed(host);
    }

    @DeleteMapping("/{code}/games/current")
    RoomView finish(@PathVariable String code, @CookieValue(name = COOKIE, required = false) String token) {
        Seat host = hostSeat(code, token);
        host.room().finish();
        return changed(host);
    }

    @PostMapping("/{code}/rounds")
    @ResponseStatus(HttpStatus.CREATED)
    RoomView newRound(@PathVariable String code, @CookieValue(name = COOKIE, required = false) String token) {
        Seat host = hostSeat(code, token);
        host.room().newRound(cards);
        return changed(host);
    }

    @PostMapping("/{code}/draws")
    @ResponseStatus(HttpStatus.CREATED)
    RoomView draw(@PathVariable String code, @CookieValue(name = COOKIE, required = false) String token,
            @RequestBody DrawRequest request) {
        Seat referee = refereeSeat(code, token);
        referee.room().draw(request.songId());
        return changed(referee);
    }

    @DeleteMapping("/{code}/draws/last")
    RoomView undoLastDraw(@PathVariable String code, @CookieValue(name = COOKIE, required = false) String token) {
        Seat referee = refereeSeat(code, token);
        referee.room().undoLastDraw();
        return changed(referee);
    }

    @PutMapping("/{code}/marks/{songId}")
    RoomView mark(@PathVariable String code, @PathVariable int songId,
            @CookieValue(name = COOKIE, required = false) String token) {
        Seat player = seat(code, token);
        player.room().mark(player.participant(), songId);
        return changed(player);
    }

    @DeleteMapping("/{code}/marks/{songId}")
    RoomView unmark(@PathVariable String code, @PathVariable int songId,
            @CookieValue(name = COOKIE, required = false) String token) {
        Seat player = seat(code, token);
        player.room().unmark(player.participant(), songId);
        return changed(player);
    }

    @PostMapping("/{code}/calls")
    @ResponseStatus(HttpStatus.CREATED)
    RoomView call(@PathVariable String code, @CookieValue(name = COOKIE, required = false) String token,
            @RequestBody CallRequest request) {
        Seat player = seat(code, token);
        player.room().call(player.participant(), kind(request.kind()));
        return changed(player);
    }

    @PostMapping("/{code}/calls/current/confirmation")
    RoomView confirmCall(@PathVariable String code, @CookieValue(name = COOKIE, required = false) String token,
            @RequestBody(required = false) ConfirmationRequest request) {
        Seat referee = refereeSeat(code, token);
        referee.room().confirmCall(request == null ? null : request.callId());
        return changed(referee);
    }

    private static CallQueue.Kind kind(String requested) {
        return Arrays.stream(CallQueue.Kind.values())
            .filter(kind -> kind.name().equals(requested))
            .findFirst()
            .orElseThrow(RoomException::callKindRequired);
    }

    /**
     * A missing room and a stranger get the same answer: this lookup is not throttled, so it
     * must not tell anyone which codes exist.
     */
    private Seat seat(String code, String token) {
        Room room;
        try {
            room = rooms.find(code);
        } catch (RoomException notFound) {
            throw RoomException.notInRoom();
        }
        return new Seat(room, room.participant(token).orElseThrow(RoomException::notInRoom));
    }

    private Seat hostSeat(String code, String token) {
        Seat seat = seat(code, token);
        if (!seat.participant().host()) {
            throw RoomException.notHost();
        }
        return seat;
    }

    private Seat refereeSeat(String code, String token) {
        Seat seat = seat(code, token);
        if (!seat.room().referee().map(seat.participant()::equals).orElse(false)) {
            throw RoomException.notReferee();
        }
        return seat;
    }

    private RoomView changed(Seat seat) {
        streams.publish(seat.room());
        return RoomView.of(seat.room(), seat.participant());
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
