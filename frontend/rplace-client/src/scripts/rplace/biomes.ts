export type BiomeType = 'PLAINE' | 'FORET' | 'DESERT' | 'GLACE' | 'MONTAGNE' | 'MER';

export interface BiomeMeta {
  label: string;
  color: string;
  multiplier: number;
}

export const BIOME_META: Record<BiomeType, BiomeMeta> = {
  PLAINE: { label: 'Plaine', color: '#C8E6C9', multiplier: 1 },
  FORET: { label: 'Forêt', color: '#81C784', multiplier: 1 },
  DESERT: { label: 'Désert', color: '#F5DEB3', multiplier: 1 },
  GLACE: { label: 'Glace', color: '#D6EEF8', multiplier: 1 },
  MONTAGNE: { label: 'Montagne', color: '#B0B8C1', multiplier: 2 },
  MER: { label: 'Mer', color: '#7FB3D5', multiplier: 3 },
};

export function getBiomeMeta(biome?: string): BiomeMeta {
  if (biome && biome in BIOME_META) {
    return BIOME_META[biome as BiomeType];
  }
  return BIOME_META.PLAINE;
}

export function getBiomeColor(biome?: string): string {
  return getBiomeMeta(biome).color;
}

export function getBiomeMultiplier(biome?: string): number {
  return getBiomeMeta(biome).multiplier;
}

export interface StructurePriceContext {
  ownerName?: string | null;
  buildingType: string;
  x: number;
  y: number;
  size: number;
}

const STRUCTURE_EFFECT_RADIUS: Record<string, number> = {
  GARAGE: 5,
  CONCESSION: 7,
  AFFAIRES: 9,
  EXPEDITION: 10,
};

export function getEffectivePixelPrice(
  pixel?: { x?: number; y?: number; price?: number; biome?: string; ownerName?: string | null } | null,
  fallbackPrice: number = 10,
  structures: StructurePriceContext[] = [],
  actorUsername?: string | null
): number {
  const base = pixel?.price && pixel.price > 0 ? pixel.price : fallbackPrice;

  let cancelBiomePenalty = false;
  let ownerMultiplier = 1.0;
  let enemyMultiplier = 1.0;

  if (pixel && typeof pixel.x === 'number' && typeof pixel.y === 'number' && structures.length > 0) {
    let hasGarageDiscount = false;
    let hasAffairesDiscount = false;
    let hasConcessionPenalty = false;
    let hasExpeditionPenalty = false;

    for (const s of structures) {
      if (!s.ownerName || !s.buildingType) continue;
      const type = s.buildingType.toUpperCase();
      const radius = STRUCTURE_EFFECT_RADIUS[type] ?? 0;
      if (radius <= 0) continue;

      const dx = Math.max(0, Math.max(s.x - pixel.x, pixel.x - (s.x + s.size - 1)));
      const dy = Math.max(0, Math.max(s.y - pixel.y, pixel.y - (s.y + s.size - 1)));
      if (Math.max(dx, dy) > radius) continue;

      const isActorOwner = Boolean(actorUsername && s.ownerName === actorUsername);
      const isPreviousOwnerEnemy = Boolean(
        pixel.ownerName && (!actorUsername || pixel.ownerName !== actorUsername) && s.ownerName === pixel.ownerName
      );

      if (isActorOwner) {
        if (type === 'GARAGE' && !hasGarageDiscount) {
          ownerMultiplier *= 0.85;
          hasGarageDiscount = true;
        } else if (type === 'AFFAIRES') {
          cancelBiomePenalty = true;
          if (!hasAffairesDiscount) {
            ownerMultiplier *= 0.70;
            hasAffairesDiscount = true;
          }
        }
      } else if (isPreviousOwnerEnemy) {
        if (type === 'CONCESSION' && !hasConcessionPenalty) {
          enemyMultiplier *= 1.50;
          hasConcessionPenalty = true;
        } else if (type === 'EXPEDITION' && !hasExpeditionPenalty) {
          enemyMultiplier *= 2.00;
          hasExpeditionPenalty = true;
        }
      }
    }
  }

  const biomeMultiplier = cancelBiomePenalty ? 1 : getBiomeMultiplier(pixel?.biome);
  return Math.max(1, Math.round(base * biomeMultiplier * ownerMultiplier * enemyMultiplier));
}
