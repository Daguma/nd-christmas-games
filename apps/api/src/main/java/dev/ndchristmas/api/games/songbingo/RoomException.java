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

    static RoomException roundNotOver() {
        return new RoomException(HttpStatus.CONFLICT, "round-not-over", "There is no finished round to follow.");
    }

    static RoomException noGame() {
        return new RoomException(HttpStatus.CONFLICT, "no-game", "There is no game to finish.");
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

    static RoomException notPlayer() {
        return new RoomException(HttpStatus.FORBIDDEN, "not-player", "Only players with a card can do that.");
    }

    static RoomException songNotOnCard() {
        return new RoomException(HttpStatus.NOT_FOUND, "song-not-on-card", "That song is not on your card.");
    }

    static RoomException ownCallPending() {
        return new RoomException(HttpStatus.CONFLICT, "own-call-pending",
            "Your marks stay while your call is being checked.");
    }

    static RoomException checkingCall() {
        return new RoomException(HttpStatus.CONFLICT, "checking-call", "Wait until the call has been checked.");
    }

    static RoomException callKindRequired() {
        return new RoomException(HttpStatus.BAD_REQUEST, "call-kind-required", "Call LINE or BINGO.");
    }

    static RoomException lineIncomplete() {
        return new RoomException(HttpStatus.CONFLICT, "line-incomplete", "Mark a whole row first.");
    }

    static RoomException bingoIncomplete() {
        return new RoomException(HttpStatus.CONFLICT, "bingo-incomplete", "Mark the whole card first.");
    }

    static RoomException callPenalised() {
        return new RoomException(HttpStatus.CONFLICT, "call-penalised",
            "Wait for the next song before calling again.");
    }

    static RoomException prizeTaken() {
        return new RoomException(HttpStatus.CONFLICT, "prize-taken", "That prize has already been won.");
    }

    static RoomException alreadyCalled() {
        return new RoomException(HttpStatus.CONFLICT, "already-called", "You have already called that.");
    }

    static RoomException noCall() {
        return new RoomException(HttpStatus.CONFLICT, "no-call", "No call is waiting.");
    }

    static RoomException callIdRequired() {
        return new RoomException(HttpStatus.BAD_REQUEST, "call-id-required", "Say which call you are confirming.");
    }

    static RoomException staleCall() {
        return new RoomException(HttpStatus.CONFLICT, "stale-call", "That call has already been checked.");
    }

    static RoomException roomFull(int maxParticipants) {
        return new RoomException(HttpStatus.CONFLICT, "room-full",
            "A room can have up to " + maxParticipants + " people.");
    }

    static RoomException tooManyRooms() {
        return new RoomException(HttpStatus.SERVICE_UNAVAILABLE, "too-many-rooms",
            "There are too many open rooms. Try again in a minute.");
    }

    static RoomException outOfRound() {
        return new RoomException(HttpStatus.CONFLICT, "out-of-round",
            "You were away too long. You play again in the next round.");
    }

    static RoomException refereeAway() {
        return new RoomException(HttpStatus.CONFLICT, "referee-away", "Wait until the referee is back.");
    }

    static RoomException playerCannotReferee() {
        return new RoomException(HttpStatus.CONFLICT, "player-cannot-referee",
            "Someone who is playing cannot become the referee.");
    }

    HttpStatus status() {
        return status;
    }

    String reason() {
        return reason;
    }
}
