/** Mirror `RoomView` and the records inside it from the API (`apps/api`, package `songbingo`). */
export type RoomState = 'LOBBY' | 'ROUND' | 'CHECKING' | 'ROUND_OVER';

export type CallKind = 'LINE' | 'BINGO';

export interface Participant {
  name: string;
  host: boolean;
}

export interface Song {
  id: number;
  title: string;
}

export interface CalledSong extends Song {
  drawn: boolean;
}

/** The call being checked. */
export interface PendingCall {
  id: number;
  player: string;
  kind: CallKind;
  /** Referee only. */
  songs?: CalledSong[];
  /** The game's verdict. Referee only. */
  valid?: boolean;
}

export interface Win {
  player: string;
  kind: CallKind;
  /** Ids of the winning row or card. */
  songs: number[];
}

export interface ResolvedCall {
  id: number;
  player: string;
  kind: CallKind;
  accepted: boolean;
  /** Ids of the claimed row or card. */
  songs: number[];
}

export interface Score {
  player: string;
  lines: number;
  bingos: number;
  score: number;
}

/** What this participant may see of the room. Optional fields are left out when they do not apply. */
export interface RoomSnapshot {
  code: string;
  you: Participant;
  participants: Participant[];
  referee: string | null;
  state: RoomState;
  drawn: Song[];
  /** Three rows of three songs. Players in a game only. */
  card?: Song[][];
  /** The list as written. Host only. */
  songs?: string[];
  /** The list with the ids used by draws. Referee only, during a game. */
  songList?: Song[];
  wins: Win[];
  scoreboard: Score[];
  call?: PendingCall;
  lastCall?: ResolvedCall;
  /** Players only, as are `penalised`, `ownCallPending` and `out`. */
  marks?: number[];
  penalised?: boolean;
  /** Whether any of your calls is queued or being checked. */
  ownCallPending?: boolean;
  /** Away too long to go on with this round. */
  out?: boolean;
  /** During a game only. */
  refereeAway?: boolean;
}
