import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';

/** Mirrors `GameSummary` from the API (`apps/api`). */
export interface GameSummary {
  id: string;
  slug: string;
  title: string;
  minPlayers: number;
  /** `null` when the game has no maximum. */
  maxPlayers: number | null;
}

@Injectable({ providedIn: 'root' })
export class GameCatalogService {
  private readonly http = inject(HttpClient);

  list(): Observable<GameSummary[]> {
    return this.http.get<GameSummary[]>('/api/games');
  }
}
