package dev.ndchristmas.api.games.songbingo;

import java.util.List;

import com.fasterxml.jackson.annotation.JsonInclude;

/** What one participant is allowed to see of a room. Tokens never leave the server through it. */
record RoomView(String code, ParticipantView you, List<ParticipantView> participants, String referee,
        Room.State state, List<Room.Song> drawn, @JsonInclude(JsonInclude.Include.NON_NULL) List<List<Room.Song>> card,
        @JsonInclude(JsonInclude.Include.NON_NULL) List<String> songs,
        @JsonInclude(JsonInclude.Include.NON_NULL) List<Room.Song> songList, List<CallQueue.Win> wins,
        List<Scoreboard.Score> scoreboard,
        @JsonInclude(JsonInclude.Include.NON_NULL) CallView call,
        @JsonInclude(JsonInclude.Include.NON_NULL) CallQueue.Resolved lastCall,
        @JsonInclude(JsonInclude.Include.NON_NULL) List<Integer> marks,
        @JsonInclude(JsonInclude.Include.NON_NULL) Boolean penalised,
        @JsonInclude(JsonInclude.Include.NON_NULL) Boolean ownCallPending,
        @JsonInclude(JsonInclude.Include.NON_NULL) Boolean out,
        @JsonInclude(JsonInclude.Include.NON_NULL) Boolean refereeAway) {

    /** The call being checked. Only the referee gets the songs and the verdict. */
    record CallView(int id, String player, CallQueue.Kind kind,
            @JsonInclude(JsonInclude.Include.NON_NULL) List<CallQueue.CalledSong> songs,
            @JsonInclude(JsonInclude.Include.NON_NULL) Boolean valid) {

        static CallView of(CallQueue.Call call, boolean referee) {
            return new CallView(call.id(), call.caller().name(), call.kind(), referee ? call.songs() : null,
                referee ? call.valid() : null);
        }
    }

    record ParticipantView(String name, boolean host) {

        static ParticipantView of(Room.Participant participant) {
            return new ParticipantView(participant.name(), participant.host());
        }
    }

    static RoomView of(Room room, Room.Participant you) {
        // One lock for the whole snapshot: a game must not start halfway through reading it.
        synchronized (room) {
            // Not in the lobby, where the host can still swap the referee for a player.
            boolean referee = room.referee().filter(you::equals).isPresent();
            boolean callsSongs = room.state() != Room.State.LOBBY && referee;
            boolean plays = room.card(you).isPresent();
            return new RoomView(room.code(), ParticipantView.of(you),
                room.participants().stream().map(ParticipantView::of).toList(),
                room.referee().map(Room.Participant::name).orElse(null),
                room.state(), room.drawn(), room.card(you).map(RoomView::rows).orElse(null),
                // Only the host prepares the list; players must not learn it in advance.
                you.host() ? room.songs() : null,
                callsSongs ? room.numberedSongs() : null, room.wins(),
                room.scoreboard(),
                room.currentCall().map(call -> CallView.of(call, referee)).orElse(null),
                room.lastCall().orElse(null),
                plays ? room.marks(you) : null, plays ? room.isPenalised(you) : null,
                plays ? room.isCallPending(you) : null,
                plays ? room.isOut(you) : null,
                room.state() != Room.State.LOBBY ? room.isRefereeAway() : null);
        }
    }

    private static List<List<Room.Song>> rows(List<Room.Song> card) {
        return List.of(card.subList(0, 3), card.subList(3, 6), card.subList(6, 9));
    }
}
