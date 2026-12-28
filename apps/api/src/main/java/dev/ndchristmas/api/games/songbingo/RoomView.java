package dev.ndchristmas.api.games.songbingo;

import java.util.List;

/** What one participant is allowed to see of a room. Tokens never leave the server through it. */
record RoomView(String code, ParticipantView you, List<ParticipantView> participants) {

    record ParticipantView(String name, boolean host) {

        static ParticipantView of(Room.Participant participant) {
            return new ParticipantView(participant.name(), participant.host());
        }
    }

    static RoomView of(Room room, Room.Participant you) {
        return new RoomView(room.code(), ParticipantView.of(you),
            room.participants().stream().map(ParticipantView::of).toList());
    }
}
