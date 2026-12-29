import { TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { Observable } from 'rxjs';
import { SongBingoApi } from './song-bingo.api';

describe('SongBingoApi', () => {
  const room = '/api/song-bingo/rooms/ABC234';

  beforeEach(() => TestBed.configureTestingModule({ providers: [provideHttpClient(), provideHttpClientTesting()] }));

  it('calls every endpoint with its method, path and body', () => {
    const api = TestBed.inject(SongBingoApi);
    const http = TestBed.inject(HttpTestingController);
    const cases: [Observable<unknown>, string, string, unknown][] = [
      [api.create('Ana'), 'POST', '/api/song-bingo/rooms', { name: 'Ana' }],
      [api.join('ABC234', 'Luis'), 'POST', `${room}/participants`, { name: 'Luis' }],
      [api.saveSongs('ABC234', ['Jingle Bells']), 'PUT', `${room}/songs`, { songs: ['Jingle Bells'] }],
      [api.appointReferee('ABC234', 'Rita'), 'PUT', `${room}/referee`, { name: 'Rita' }],
      [api.startGame('ABC234'), 'POST', `${room}/games`, null],
      [api.finishGame('ABC234'), 'DELETE', `${room}/games/current`, null],
      [api.newRound('ABC234'), 'POST', `${room}/rounds`, null],
      [api.draw('ABC234', 7), 'POST', `${room}/draws`, { songId: 7 }],
      [api.undoLastDraw('ABC234'), 'DELETE', `${room}/draws/last`, null],
      [api.mark('ABC234', 7), 'PUT', `${room}/marks/7`, null],
      [api.unmark('ABC234', 7), 'DELETE', `${room}/marks/7`, null],
      [api.call('ABC234', 'LINE'), 'POST', `${room}/calls`, { kind: 'LINE' }],
      [api.confirmCall('ABC234', 3), 'POST', `${room}/calls/current/confirmation`, { callId: 3 }],
    ];

    for (const [request, method, url, body] of cases) {
      request.subscribe();
      const sent = http.expectOne(url);
      expect([sent.request.method, sent.request.body]).toEqual([method, body]);
      sent.flush({});
    }
    expect(api.eventsUrl('ABC234')).toBe(`${room}/events`);
    http.verify();
  });
});
