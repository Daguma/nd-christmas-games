package dev.ndchristmas.api.games.songbingo;

import org.springframework.http.HttpStatus;

/** A request the room rules reject. {@code reason} is a stable code the web app can translate. */
class RoomException extends RuntimeException {

    private final HttpStatus status;
    private final String reason;

    private RoomException(HttpStatus status, String reason, String detail) {
        super(detail);
        this.status = status;
        this.reason = reason;
    }

    static RoomException roomNotFound() {
        return new RoomException(HttpStatus.NOT_FOUND, "room-not-found", "There is no room with that code.");
    }

    static RoomException notInRoom() {
        return new RoomException(HttpStatus.UNAUTHORIZED, "not-in-room", "You are not in this room.");
    }

    static RoomException nameRequired() {
        return new RoomException(HttpStatus.BAD_REQUEST, "name-required", "Choose a name.");
    }

    static RoomException nameTooLong(int maxLength) {
        return new RoomException(HttpStatus.BAD_REQUEST, "name-too-long",
            "Choose a name of up to " + maxLength + " characters.");
    }

    static RoomException nameTaken() {
        return new RoomException(HttpStatus.CONFLICT, "name-taken", "That name is already used in this room.");
    }

    static RoomException tooManyAttempts() {
        return new RoomException(HttpStatus.TOO_MANY_REQUESTS, "too-many-attempts",
            "Too many wrong codes. Wait a minute and try again.");
    }

    HttpStatus status() {
        return status;
    }

    String reason() {
        return reason;
    }
}
