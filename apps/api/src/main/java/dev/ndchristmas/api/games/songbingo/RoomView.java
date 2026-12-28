package dev.ndchristmas.api.games.songbingo;

import java.util.List;

import com.fasterxml.jackson.annotation.JsonInclude;

/** What one participant is allowed to see of a room. Tokens never leave the server through it. */
record RoomView(String code, ParticipantView you, List<ParticipantView> participants, String referee,
        Room.State state, @JsonInclude(JsonInclude.Include.NON_NULL) List<List<Room.Song>> card,
        @JsonInclude(JsonInclude.Include.NON_NULL) List<String> songs) {

    record ParticipantView(String name, boolean host) {

        static ParticipantView of(Room.Participant participant) {
            return new ParticipantView(participant.name(), participant.host());
        }
    }

    static RoomView of(Room room, Room.Participant you) {
        // One lock for the whole snapshot: a game must not start halfway through reading it.
        synchronized (room) {
            return new RoomView(room.code(), ParticipantView.of(you),
                room.participants().stream().map(ParticipantView::of).toList(),
                room.referee().map(Room.Participant::name).orElse(null),
                room.state(), room.card(you).map(RoomView::rows).orElse(null),
                // Only the host prepares the list; players must not learn it in advance.
                you.host() ? room.songs() : null);
        }
    }

    private static List<List<Room.Song>> rows(List<Room.Song> card) {
        return List.of(card.subList(0, 3), card.subList(3, 6), card.subList(6, 9));
    }
}
