import { ChangeDetectionStrategy, Component } from '@angular/core';
import { RouterOutlet } from '@angular/router';

@Component({
  imports: [RouterOutlet],
  selector: 'xg-root',
  changeDetection: ChangeDetectionStrategy.OnPush,
  templateUrl: './app.html',
  // Full-height column so that <main> (flex-1) pushes the footer to the bottom of short pages.
  host: { class: 'flex min-h-dvh flex-col' },
})
export class App {}
