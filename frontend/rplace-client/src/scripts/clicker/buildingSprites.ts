const buildingSpriteModules = import.meta.glob('../../assets/building/*.png', {
  eager: true,
  import: 'default',
}) as Record<string, string>;

const spritesByFilename: Record<string, string> = Object.fromEntries(
  Object.entries(buildingSpriteModules).map(([path, url]) => {
    const filename = path.split('/').pop() ?? '';
    return [filename, url];
  }),
);

export function getBuildingSpriteUrl(spriteName?: string): string {
  const target = spriteName && spritesByFilename[spriteName] ? spriteName : 'default.png';
  return spritesByFilename[target] ?? '';
}
