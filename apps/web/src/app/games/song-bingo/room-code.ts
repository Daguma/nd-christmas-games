/** Codes are read aloud and typed by hand: capitals, without spaces or other signs. */
export function normaliseCode(typed: string): string {
  return typed.toUpperCase().replace(/[^A-Z0-9]/g, '');
}
