import { Route } from '@angular/router';

export const appRoutes: Route[] = [
  { path: '', title: 'Christmas Games', loadComponent: () => import('./home/home').then((m) => m.Home) },
  {
    path: 'games/christmas-song-bingo',
    title: 'Christmas Song Bingo – Christmas Games',
    loadComponent: () => import('./games/song-bingo/song-bingo-page').then((m) => m.SongBingoPage),
  },
  { path: '**', redirectTo: '' },
];
