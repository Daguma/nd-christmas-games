import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { CallKind, RoomSnapshot } from './song-bingo.models';

const ROOMS = '/api/song-bingo/rooms';

/**
 * Every Song Bingo endpoint. The session cookie is scoped to the path with the code in capitals,
 * so `code` must be the upper case one, as snapshots carry it.
 */
@Injectable({ providedIn: 'root' })
export class SongBingoApi {
  private readonly http = inject(HttpClient);

  create(name: string): Observable<RoomSnapshot> {
    return this.http.post<RoomSnapshot>(ROOMS, { name });
  }

  join(code: string, name: string): Observable<RoomSnapshot> {
    return this.http.post<RoomSnapshot>(this.room(code, 'participants'), { name });
  }

  eventsUrl(code: string): string {
    return this.room(code, 'events');
  }

  saveSongs(code: string, songs: string[]): Observable<RoomSnapshot> {
    return this.http.put<RoomSnapshot>(this.room(code, 'songs'), { songs });
  }

  appointReferee(code: string, name: string): Observable<RoomSnapshot> {
    return this.http.put<RoomSnapshot>(this.room(code, 'referee'), { name });
  }

  startGame(code: string): Observable<RoomSnapshot> {
    return this.http.post<RoomSnapshot>(this.room(code, 'games'), null);
  }

  finishGame(code: string): Observable<RoomSnapshot> {
    return this.http.delete<RoomSnapshot>(this.room(code, 'games/current'));
  }

  newRound(code: string): Observable<RoomSnapshot> {
    return this.http.post<RoomSnapshot>(this.room(code, 'rounds'), null);
  }

  draw(code: string, songId: number): Observable<RoomSnapshot> {
    return this.http.post<RoomSnapshot>(this.room(code, 'draws'), { songId });
  }

  undoLastDraw(code: string): Observable<RoomSnapshot> {
    return this.http.delete<RoomSnapshot>(this.room(code, 'draws/last'));
  }

  mark(code: string, songId: number): Observable<RoomSnapshot> {
    return this.http.put<RoomSnapshot>(this.room(code, `marks/${songId}`), null);
  }

  unmark(code: string, songId: number): Observable<RoomSnapshot> {
    return this.http.delete<RoomSnapshot>(this.room(code, `marks/${songId}`));
  }

  call(code: string, kind: CallKind): Observable<RoomSnapshot> {
    return this.http.post<RoomSnapshot>(this.room(code, 'calls'), { kind });
  }

  /** `callId` names the call the referee saw, so that no other one is confirmed by mistake. */
  confirmCall(code: string, callId: number): Observable<RoomSnapshot> {
    return this.http.post<RoomSnapshot>(this.room(code, 'calls/current/confirmation'), { callId });
  }

  private room(code: string, resource: string): string {
    return `${ROOMS}/${encodeURIComponent(code)}/${resource}`;
  }
}
