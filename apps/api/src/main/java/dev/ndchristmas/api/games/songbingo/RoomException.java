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

    static RoomException notHost() {
        return new RoomException(HttpStatus.FORBIDDEN, "not-host", "Only the host can do that.");
    }

    static RoomException songsRequired() {
        return new RoomException(HttpStatus.BAD_REQUEST, "songs-required", "Send the song list.");
    }

    static RoomException titleTooLong(int maxLength) {
        return new RoomException(HttpStatus.BAD_REQUEST, "title-too-long",
            "Song titles can have up to " + maxLength + " characters.");
    }

    static RoomException tooManySongs(int maxSongs) {
        return new RoomException(HttpStatus.BAD_REQUEST, "too-many-songs",
            "A list can have up to " + maxSongs + " songs.");
    }

    static RoomException participantNotFound() {
        return new RoomException(HttpStatus.NOT_FOUND, "participant-not-found", "Nobody in the room has that name.");
    }

    static RoomException hostCannotReferee() {
        return new RoomException(HttpStatus.CONFLICT, "host-cannot-referee", "The host cannot be the referee.");
    }

    static RoomException gameStarted() {
        return new RoomException(HttpStatus.CONFLICT, "game-started", "The game has already started.");
    }

    static RoomException gameRunning() {
        return new RoomException(HttpStatus.CONFLICT, "game-running", "Wait until the game has finished.");
    }

    static RoomException songsMissing() {
        return new RoomException(HttpStatus.CONFLICT, "songs-missing", "Create a song list first.");
    }

    static RoomException notEnoughSongs(int minSongs) {
        return new RoomException(HttpStatus.CONFLICT, "not-enough-songs",
            "The list needs at least " + minSongs + " different songs.");
    }

    static RoomException refereeRequired() {
        return new RoomException(HttpStatus.CONFLICT, "referee-required", "Choose a referee first.");
    }

    static RoomException notEnoughPlayers(int minPlayers) {
        return new RoomException(HttpStatus.CONFLICT, "not-enough-players",
            "At least " + minPlayers + " players are needed, besides the referee.");
    }

    static RoomException notReferee() {
        return new RoomException(HttpStatus.FORBIDDEN, "not-referee", "Only the referee can do that.");
    }

    static RoomException noRound() {
        return new RoomException(HttpStatus.CONFLICT, "no-round", "There is no round in progress.");
    }

    static RoomException songRequired() {
        return new RoomException(HttpStatus.BAD_REQUEST, "song-required", "Choose a song.");
    }

    static RoomException songNotFound() {
        return new RoomException(HttpStatus.NOT_FOUND, "song-not-found", "That song is not on the list.");
    }

    static RoomException alreadyDrawn() {
        return new RoomException(HttpStatus.CONFLICT, "already-drawn", "That song has already been drawn.");
    }

    static RoomException nothingDrawn() {
        return new RoomException(HttpStatus.CONFLICT, "nothing-drawn", "No song has been drawn yet.");
    }

    HttpStatus status() {
        return status;
    }

    String reason() {
        return reason;
    }
}
