export const REGIONS = ['eu', 'us'] as const;
export type Region = (typeof REGIONS)[number];

const UUID = /^[0-9a-f]{8}-[0-9a-f]{4}-[1-8][0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$/i;
// Nombre-apellido en minúsculas: letras (con acentos), apóstrofos y guiones.
const SLUG = /^[\p{L}\p{M}'’]{2,24}-[\p{L}\p{M}'’-]{1,32}$/u;

export function parseRegion(value: string | null | undefined): Region | null {
  return (REGIONS as readonly string[]).includes(value ?? '') ? (value as Region) : null;
}

export function isInstallId(value: unknown): value is string {
  return typeof value === 'string' && UUID.test(value);
}

export function parseSlug(value: string | null | undefined): string | null {
  if (!value || value.length > 60) return null;
  const slug = value.normalize('NFC').toLowerCase();
  return SLUG.test(slug) ? slug : null;
}

/** Lista de ids numéricos separados por comas: sin repetidos, máximo `max`. */
export function parseIds(value: string | null, max = 40): number[] | null {
  if (!value) return null;
  const parts = value.split(',');
  if (parts.length > max) return null;
  const ids = new Set<number>();
  for (const part of parts) {
    if (!/^[1-9][0-9]{0,9}$/.test(part)) return null;
    ids.add(Number(part));
  }
  return [...ids];
}
