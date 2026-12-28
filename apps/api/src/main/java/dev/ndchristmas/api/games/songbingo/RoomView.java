package dev.ndchristmas.api.games.songbingo;

import java.util.List;

import com.fasterxml.jackson.annotation.JsonInclude;

/** What one participant is allowed to see of a room. Tokens never leave the server through it. */
record RoomView(String code, ParticipantView you, List<ParticipantView> participants, String referee,
        @JsonInclude(JsonInclude.Include.NON_NULL) List<String> songs) {

    record ParticipantView(String name, boolean host) {

        static ParticipantView of(Room.Participant participant) {
            return new ParticipantView(participant.name(), participant.host());
        }
    }

    static RoomView of(Room room, Room.Participant you) {
        return new RoomView(room.code(), ParticipantView.of(you),
            room.participants().stream().map(ParticipantView::of).toList(),
            room.referee().map(Room.Participant::name).orElse(null),
            // Only the host prepares the list; players must not learn it in advance.
            you.host() ? room.songs() : null);
    }
}
