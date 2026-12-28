/**
 * A title as it is compared when searching: without accents or case, and with the apostrophe and
 * spacing that a phone keyboard may change.
 */
export function searchable(text: string): string {
  return text
    .normalize('NFD')
    .replace(/\p{M}/gu, '')
    .replace(/[‘’´`]/g, "'")
    .replace(/\s+/g, ' ')
    .trim()
    .toLowerCase();
}
