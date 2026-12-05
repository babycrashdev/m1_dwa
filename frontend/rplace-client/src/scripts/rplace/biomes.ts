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

export function getEffectivePixelPrice(
  pixel?: { price?: number; biome?: string } | null,
  fallbackPrice: number = 10
): number {
  const base = pixel?.price && pixel.price > 0 ? pixel.price : fallbackPrice;
  return base * getBiomeMultiplier(pixel?.biome);
}
