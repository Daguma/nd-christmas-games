// Mirrors `TypedText` and `Room.saveSongs` in the API, so that the count matches what is saved.
/** Soft hyphen, zero-width space, word joiner, byte order mark and direction marks. */
const INVISIBLE = /[\u00AD\u180E\u200B\u200E\u200F\u202A-\u202E\u2060-\u2064\u2066-\u2069\uFEFF]/g;
const SPACES = /[\s\p{Z}\u0085]+/gu;
const FORMAT = /\p{Cf}/gu;

function clean(title: string): string {
  return title.replace(INVISIBLE, '').replace(SPACES, ' ').trim();
}

/** The list as the server would keep it: no blank lines, no repeated titles. */
export function differentSongs(lines: string[]): string[] {
  const seen = new Set<string>();
  return lines.flatMap((line) => {
    const compared = clean(line.replace(FORMAT, '')).toUpperCase().toLowerCase();
    if (!compared || seen.has(compared)) {
      return [];
    }
    seen.add(compared);
    return [clean(line)];
  });
}
