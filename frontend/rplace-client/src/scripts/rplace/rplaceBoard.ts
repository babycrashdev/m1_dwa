/* Aider par l'IA pour structurer et faire fonctionner correctement, 
ici il y a eu tellement de modif lors des debbugages et des merges que je sais plus quoi a etait fait a l'ia 
et quoi a etait fait par moi */
import { ref, onMounted, onUnmounted, watch, computed } from 'vue';
import { useRPlaceStore, type PixelData } from '../../stores/rplace';
import { useAuthStore } from '../../stores/auth';
import { useBrushPanelStore } from '../../stores/rplace/brushPanel';
import { usePipetteStore } from '../../stores/rplace/pipette';
import { useStructuresStore } from '../../stores/rplace/structures';
import { useUpgradeStore } from '../../stores/clicker/upgradeStore';
import { getBuildingSpriteUrl } from '../clicker/buildingSprites';
import { getBiomeColor } from './biomes';

export function useRPlaceBoard() {
  const store = useRPlaceStore();
  const authStore = useAuthStore();
  const brushStore = useBrushPanelStore();
  const pipetteStore = usePipetteStore();
  const structuresStore = useStructuresStore();
  const upgradeStore = useUpgradeStore();
  const canvasRef = ref<HTMLCanvasElement | null>(null);
  let ctx: CanvasRenderingContext2D | null = null;
  let animationFrame: number;

  const offscreenCanvas = document.createElement('canvas');
  let offscreenCtx: CanvasRenderingContext2D | null = null;

  const spriteImageCache = new Map<string, HTMLImageElement>();

  const getStructureSpriteImage = (buildingType: string): HTMLImageElement | null => {
    const key = buildingType.toUpperCase();
    const spriteName = upgradeStore.config?.upgrades[key]?.sprite;
    const url = getBuildingSpriteUrl(spriteName);
    if (!url) return null;

    let img = spriteImageCache.get(url);
    if (!img) {
      img = new Image();
      img.src = url;
      spriteImageCache.set(url, img);
    }
    return img.complete && img.naturalWidth > 0 ? img : null;
  };

  const setupBuffer = () => {
    offscreenCanvas.width = store.gridSize;
    offscreenCanvas.height = store.gridSize;
    offscreenCtx = offscreenCanvas.getContext('2d', { alpha: false });
  };

  const getPixelRenderColor = (pixel?: PixelData): string => {
    if (pixel?.ownerName) {
      return pixel.color || '#FFFFFF';
    }
    return getBiomeColor(pixel?.biome);
  };

  const updateBuffer = () => {
    if (!offscreenCtx) return;
    offscreenCtx.fillStyle = getBiomeColor('PLAINE');
    offscreenCtx.fillRect(0, 0, store.gridSize, store.gridSize);

    for (let i = 0; i < store.pixels.length; i++) {
      const x = i % store.gridSize;
      const y = Math.floor(i / store.gridSize);
      const pixel = store.pixels[i];
      if (pixel) {
        offscreenCtx.fillStyle = getPixelRenderColor(pixel);
        offscreenCtx.fillRect(x, y, 1, 1);
      }
    }
  };

  const updatePixelOnBuffer = (pixel: PixelData) => {
    if (!offscreenCtx) return;
    offscreenCtx.fillStyle = getPixelRenderColor(pixel);
    offscreenCtx.fillRect(pixel.x, pixel.y, 1, 1);
  };

  watch(() => store.isInitialLoaded, (loaded) => {
    if (loaded) updateBuffer();
  });

  const unsubscribeOnAction = store.$onAction(({ name, args, after }) => {
    if (name === 'updatePixelFromWS') {
      after(() => {
        const [data] = args as [PixelData | PixelData[]];
        if (Array.isArray(data)) {
          data.forEach((p) => updatePixelOnBuffer(p));
        } else if (data) {
          updatePixelOnBuffer(data);
        }
      });
    }
  });

  let isUnmounted = false;
  let mountedCanvas: HTMLCanvasElement | null = null;

  const camera = {
    x: 0,
    y: 0,
    scale: 10,
    isDragging: false,
    dragMoved: false,
    lastMouseX: 0,
    lastMouseY: 0
  };

  const overviewImage = new Image();
  let isImageLoaded = false;
  overviewImage.onload = () => { isImageLoaded = true; };

  const mousePos = ref({ x: 0, y: 0 });

  const formatDate = (dateStr: string) => {
    if (!dateStr) return '';
    const date = new Date(dateStr);
    return date.toLocaleString('fr-FR', {
      hour: '2-digit',
      minute: '2-digit',
      day: '2-digit',
      month: '2-digit'
    });
  };

  const drawCapitalMarker = (context: CanvasRenderingContext2D, x: number, y: number) => {
    context.save();
    context.strokeStyle = '#FFD700';
    context.lineWidth = Math.max(0.08, 1.4 / camera.scale);
    context.strokeRect(x + 0.06, y + 0.06, 0.88, 0.88);

    // Petite étoile dorée centrée sur la case
    const cx = x + 0.5;
    const cy = y + 0.5;
    const outerR = 0.28;
    const innerR = 0.12;
    context.fillStyle = '#FFD700';
    context.beginPath();
    for (let i = 0; i < 10; i++) {
      const r = i % 2 === 0 ? outerR : innerR;
      const angle = (Math.PI / 5) * i - Math.PI / 2;
      const px = cx + Math.cos(angle) * r;
      const py = cy + Math.sin(angle) * r;
      if (i === 0) context.moveTo(px, py);
      else context.lineTo(px, py);
    }
    context.closePath();
    context.fill();
    context.restore();
  };

  // Réalisé et débuggé grâce à l'IA
  const draw = () => {
    if (!ctx || !canvasRef.value) return;

    const dpr = window.devicePixelRatio || 1;
    const rect = canvasRef.value.getBoundingClientRect();
    const gridSize = store.gridSize;
    const currentUsername = authStore.user?.username;

    ctx.setTransform(dpr, 0, 0, dpr, 0, 0);
    ctx.clearRect(0, 0, canvasRef.value.width / dpr, canvasRef.value.height / dpr);

    ctx.translate(Math.round(rect.width / 2 + camera.x), Math.round(rect.height / 2 + camera.y));
    ctx.scale(camera.scale, camera.scale);
    ctx.translate(-gridSize / 2, -gridSize / 2);

    const copyWidth = gridSize;
    const viewWidth = rect.width / camera.scale;
    const viewHeight = rect.height / camera.scale;
    const startCopy = Math.floor((-camera.x / camera.scale - viewWidth / 2) / copyWidth);
    const endCopy = Math.ceil((-camera.x / camera.scale + viewWidth / 2) / copyWidth);

    const worldLeft = -camera.x / camera.scale - viewWidth / 2 + gridSize / 2;
    const worldRight = -camera.x / camera.scale + viewWidth / 2 + gridSize / 2;
    const worldTop = -camera.y / camera.scale - viewHeight / 2 + gridSize / 2;
    const worldBottom = -camera.y / camera.scale + viewHeight / 2 + gridSize / 2;

    const visMinY = Math.max(0, Math.floor(worldTop));
    const visMaxY = Math.min(gridSize - 1, Math.ceil(worldBottom));

    for (let i = startCopy; i <= endCopy; i++) {
      const offsetX = i * gridSize;

      if (camera.scale < 5 && isImageLoaded) {
        ctx.imageSmoothingEnabled = true;
      } else {
        ctx.imageSmoothingEnabled = false;
        // Couches 1 & 2 : Fond Biomes (neutre) + Couleur Joueur (possédé)
        ctx.drawImage(offscreenCanvas, offsetX, 0, gridSize, gridSize);

        const visMinX = Math.max(0, Math.floor(worldLeft - offsetX));
        const visMaxX = Math.min(gridSize - 1, Math.ceil(worldRight - offsetX));

        // Couche 3 : Frontières en pointillés (si taille d'une case >= 4 px)
        if (camera.scale >= 4 && visMinX <= visMaxX && visMinY <= visMaxY) {
          ctx.save();
          ctx.translate(offsetX, 0);
          ctx.strokeStyle = 'rgba(15, 23, 42, 0.85)';
          ctx.lineWidth = Math.max(0.08, 1.5 / camera.scale);
          ctx.setLineDash([0.25, 0.2]);
          ctx.beginPath();

          const borderMinX = Math.max(0, visMinX - 1);
          const borderMinY = Math.max(0, visMinY - 1);

          for (let y = borderMinY; y <= visMaxY; y++) {
            const rowOffset = y * gridSize;
            for (let x = borderMinX; x <= visMaxX; x++) {
              const pixel = store.pixels[rowOffset + x];
              const owner = pixel?.ownerName;

              if (x === 0 && owner) {
                ctx.moveTo(0, y);
                ctx.lineTo(0, y + 1);
              }

              if (x + 1 < gridSize) {
                const rightOwner = store.pixels[rowOffset + x + 1]?.ownerName;
                if ((owner || rightOwner) && owner !== rightOwner) {
                  ctx.moveTo(x + 1, y);
                  ctx.lineTo(x + 1, y + 1);
                }
              } else if (owner) {
                ctx.moveTo(gridSize, y);
                ctx.lineTo(gridSize, y + 1);
              }

              if (y === 0 && owner) {
                ctx.moveTo(x, 0);
                ctx.lineTo(x + 1, 0);
              }

              if (y + 1 < gridSize) {
                const bottomOwner = store.pixels[(y + 1) * gridSize + x]?.ownerName;
                if ((owner || bottomOwner) && owner !== bottomOwner) {
                  ctx.moveTo(x, y + 1);
                  ctx.lineTo(x + 1, y + 1);
                }
              } else if (owner) {
                ctx.moveTo(x, gridSize);
                ctx.lineTo(x + 1, gridSize);
              }
            }
          }

          ctx.stroke();
          ctx.setLineDash([]);
          ctx.restore();
        }

        // Couche 4 : Marqueur Capitale
        if (visMinX <= visMaxX && visMinY <= visMaxY) {
          ctx.save();
          ctx.translate(offsetX, 0);
          for (let y = visMinY; y <= visMaxY; y++) {
            const rowOffset = y * gridSize;
            for (let x = visMinX; x <= visMaxX; x++) {
              const pixel = store.pixels[rowOffset + x];
              if (pixel?.isCapital) {
                drawCapitalMarker(ctx, x, y);
              }
            }
          }
          ctx.restore();
        }

        // Couche 5 : Structures déployées (S×S sprite + bordure propriétaire + barre de PV)
        if (structuresStore.structures.length > 0 && visMinX <= visMaxX && visMinY <= visMaxY) {
          ctx.save();
          ctx.translate(offsetX, 0);
          for (const s of structuresStore.structures) {
            if (s.x + s.size <= visMinX || s.x > visMaxX || s.y + s.size <= visMinY || s.y > visMaxY) {
              continue;
            }
            const isMine = currentUsername && s.ownerName === currentUsername;
            ctx.fillStyle = isMine ? 'rgba(34, 197, 94, 0.18)' : 'rgba(239, 68, 68, 0.18)';
            ctx.fillRect(s.x, s.y, s.size, s.size);

            const spriteImg = getStructureSpriteImage(s.buildingType);
            if (spriteImg) {
              ctx.imageSmoothingEnabled = true;
              ctx.drawImage(spriteImg, s.x + 0.1, s.y + 0.1, s.size - 0.2, s.size - 0.2);
              ctx.imageSmoothingEnabled = false;
            }

            ctx.strokeStyle = isMine ? '#22c55e' : '#ef4444';
            ctx.lineWidth = Math.max(0.1, 2 / camera.scale);
            ctx.strokeRect(s.x + 0.05, s.y + 0.05, s.size - 0.1, s.size - 0.1);

            const isHovered =
              store.hoveredPixel.x >= s.x &&
              store.hoveredPixel.x < s.x + s.size &&
              store.hoveredPixel.y >= s.y &&
              store.hoveredPixel.y < s.y + s.size;

            if (s.hp < s.maxHp || isHovered) {
              const barY = Math.max(0, s.y - 0.35);
              const barH = 0.25;
              const ratio = Math.max(0, Math.min(1, s.hp / Math.max(1, s.maxHp)));
              ctx.fillStyle = 'rgba(15, 23, 42, 0.85)';
              ctx.fillRect(s.x, barY, s.size, barH);
              ctx.fillStyle = ratio > 0.5 ? '#22c55e' : ratio > 0.25 ? '#f59e0b' : '#ef4444';
              ctx.fillRect(s.x + 0.04, barY + 0.04, (s.size - 0.08) * ratio, barH - 0.08);
            }
          }
          ctx.restore();
        }

        // Prévisualisation au survol (mode Déploiement bâtiment OU placement pixel/pinceau)
        if (store.hoveredPixel.x !== -1 && authStore.isAuthenticated) {
          if (structuresStore.deployMode?.active) {
            const size = structuresStore.deployMode.size;
            const half = Math.floor(size / 2);
            const deployX = store.hoveredPixel.x - half;
            const deployY = store.hoveredPixel.y - half;
            const check = structuresStore.canDeployAt(deployX, deployY, size);

            ctx.save();
            ctx.translate(offsetX, 0);
            ctx.fillStyle = check.valid ? 'rgba(34, 197, 94, 0.35)' : 'rgba(239, 68, 68, 0.35)';
            ctx.strokeStyle = check.valid ? '#22c55e' : '#ef4444';
            ctx.lineWidth = Math.max(0.12, 2.2 / camera.scale);
            ctx.fillRect(deployX, deployY, size, size);
            ctx.strokeRect(deployX, deployY, size, size);

            const previewSprite = getStructureSpriteImage(structuresStore.deployMode.buildingType);
            if (previewSprite) {
              ctx.globalAlpha = 0.75;
              ctx.imageSmoothingEnabled = true;
              ctx.drawImage(previewSprite, deployX + 0.1, deployY + 0.1, size - 0.2, size - 0.2);
              ctx.imageSmoothingEnabled = false;
            }
            ctx.restore();
          } else if (store.cooldownMs === 0) {
            ctx.save();
            ctx.translate(offsetX, 0);
            ctx.fillStyle = store.selectedColor;
            ctx.globalAlpha = 0.5;

            if (brushStore.isBrushActive && store.hasCapital) {
              const offset = Math.floor(brushStore.brushSize / 2);
              const cx = store.hoveredPixel.x;
              const cy = Math.max(offset, Math.min(store.hoveredPixel.y, gridSize - 1 - offset));

              const radiusSq = Math.pow((brushStore.brushSize - 0.5) / 2, 2);

              ctx.save();
              ctx.strokeStyle = '#ffffff';
              ctx.lineWidth = 0.1;
              for (let dy = -offset; dy <= offset; dy++) {
                for (let dx = -offset; dx <= offset; dx++) {
                  if (brushStore.brushShape === 'circle') {
                    const distSq = dx * dx + dy * dy;
                    if (distSq > radiusSq) continue;
                  }

                  const nx = ((cx + dx) % gridSize + gridSize) % gridSize;
                  const ny = cy + dy;
                  ctx.fillRect(nx + 0.1, ny + 0.1, 0.8, 0.8);
                  ctx.strokeRect(nx, ny, 1, 1);
                }
              }
              ctx.restore();
            } else {
              ctx.save();
              ctx.strokeStyle = '#ffffff';
              ctx.lineWidth = 0.1;
              ctx.fillRect(store.hoveredPixel.x + 0.1, store.hoveredPixel.y + 0.1, 0.8, 0.8);
              ctx.strokeRect(store.hoveredPixel.x, store.hoveredPixel.y, 1, 1);
              ctx.restore();
            }
            ctx.restore();
          }
        }
      }
    }

    animationFrame = requestAnimationFrame(draw);
  };

  // Réalisé et débuggé grâce à l'IA
  const handleResize = () => {
    if (canvasRef.value) {
      const dpr = window.devicePixelRatio || 1;
      const rect = canvasRef.value.parentElement?.getBoundingClientRect();
      if (rect) {
        canvasRef.value.width = rect.width * dpr;
        canvasRef.value.height = rect.height * dpr;
        canvasRef.value.style.width = `${rect.width}px`;
        canvasRef.value.style.height = `${rect.height}px`;
      }
    }
  };

  // Réalisé et débuggé grâce à l'IA
  const handleMouseDown = (e: MouseEvent) => {
    if (e.button === 0) {
      camera.isDragging = true;
      camera.dragMoved = false;
      camera.lastMouseX = e.clientX;
      camera.lastMouseY = e.clientY;
    }
  };

  // Réalisé et débuggé grâce à l'IA
  const handleMouseMove = (e: MouseEvent) => {
    mousePos.value = { x: e.clientX, y: e.clientY };
    const { x, y } = screenToGrid(e.clientX, e.clientY);
    if (x >= 0 && x < store.gridSize && y >= 0 && y < store.gridSize) {
      store.hoveredPixel = { x, y };
    } else {
      store.hoveredPixel = { x: -1, y: -1 };
    }

    if (camera.isDragging && canvasRef.value) {
      const rect = canvasRef.value.getBoundingClientRect();
      const dx = e.clientX - camera.lastMouseX;
      const dy = e.clientY - camera.lastMouseY;

      if (Math.abs(dx) > 5 || Math.abs(dy) > 5) {
        camera.dragMoved = true;
      }

      camera.x += dx;
      camera.y += dy;

      const totalWidth = store.gridSize * camera.scale;
      camera.x = ((camera.x + totalWidth / 2) % totalWidth + totalWidth) % totalWidth - totalWidth / 2;

      const limitY = Math.max(0, (store.gridSize * camera.scale) / 2 - rect.height / 2);
      camera.y = Math.min(limitY, Math.max(-limitY, camera.y));

      camera.lastMouseX = e.clientX;
      camera.lastMouseY = e.clientY;
    }
  };

  // Réalisé et débuggé grâce à l'IA
  const handleMouseUp = (e: MouseEvent) => {
    if (camera.isDragging && !camera.dragMoved) {
      const { x, y } = screenToGrid(e.clientX, e.clientY);
      if (y < 0 || y >= store.gridSize) {
        camera.isDragging = false;
        return;
      }

      if (structuresStore.deployMode?.active) {
        const half = Math.floor(structuresStore.deployMode.size / 2);
        structuresStore.confirmDeploy(x - half, y - half);
        camera.isDragging = false;
        return;
      }

      if (pipetteStore.isActive) {
        const index = y * store.gridSize + x;
        const pixelColor = store.pixels[index]?.color || '#FFFFFF';
        pipetteStore.pickColor(pixelColor);
        camera.isDragging = false;
        return;
      }

      if (authStore.isAuthenticated) {
        try {
          if (brushStore.isBrushActive && store.hasCapital) {
            const offset = Math.floor(brushStore.brushSize / 2);
            const cx = x;
            const cy = Math.max(offset, Math.min(y, store.gridSize - 1 - offset));
            brushStore.placeBrushPixels(cx, cy);
          } else {
            store.placePixel(x, y);
          }
        } catch (error: any) {
          console.warn(error.message);
        }
      } else {
        store.triggerSoldePannel("Veuillez vous connecter pour placer un pixel");
      }
    }
    camera.isDragging = false;
  };

  // Réalisé et débuggé grâce à l'IA
  const handleWheel = (e: WheelEvent) => {
    e.preventDefault();
    if (!canvasRef.value) return;

    const rect = canvasRef.value.getBoundingClientRect();
    const zoomSpeed = 0.1;
    const delta = e.deltaY > 0 ? 1 - zoomSpeed : 1 + zoomSpeed;
    const oldScale = camera.scale;

    const minScale = Math.min(rect.width / store.gridSize, rect.height / store.gridSize);
    const newScale = Math.min(Math.max(camera.scale * delta, minScale), 100);

    const mouseX = e.clientX - rect.left - rect.width / 2;
    const mouseY = e.clientY - rect.top - rect.height / 2;

    camera.x -= (mouseX - camera.x) * (newScale / oldScale - 1);
    camera.y -= (mouseY - camera.y) * (newScale / oldScale - 1);
    camera.scale = newScale;

    const totalWidth = store.gridSize * newScale;
    camera.x = ((camera.x + totalWidth / 2) % totalWidth + totalWidth) % totalWidth - totalWidth / 2;

    const limitY = Math.max(0, (store.gridSize * camera.scale) / 2 - rect.height / 2);
    camera.y = Math.min(limitY, Math.max(-limitY, camera.y));
  };

  const screenToGrid = (screenX: number, screenY: number) => {
    if (!canvasRef.value) return { x: -1, y: -1 };

    const dpr = window.devicePixelRatio || 1;
    const rect = canvasRef.value.getBoundingClientRect();

    const x = (screenX - rect.left - rect.width / 2) * dpr;
    const y = (screenY - rect.top - rect.height / 2) * dpr;

    const worldX = (x / dpr - camera.x) / camera.scale + store.gridSize / 2;
    const worldY = (y / dpr - camera.y) / camera.scale + store.gridSize / 2;

    return {
      x: ((Math.floor(worldX) % store.gridSize) + store.gridSize) % store.gridSize,
      y: Math.floor(worldY)
    };
  };

  onMounted(async () => {
    if (canvasRef.value) {
      await store.fetchConfig();
      if (isUnmounted || !canvasRef.value) return;

      setupBuffer();

      const canvas = canvasRef.value;
      mountedCanvas = canvas;
      ctx = canvas.getContext('2d', { alpha: false });
      if (ctx) {
        ctx.imageSmoothingEnabled = false;
      }

      handleResize();
      window.addEventListener('resize', handleResize);
      canvas.addEventListener('mousedown', handleMouseDown);
      window.addEventListener('mousemove', handleMouseMove);
      window.addEventListener('mouseup', handleMouseUp);
      canvas.addEventListener('wheel', handleWheel, { passive: false });

      await store.fetchInitialBoard();
      if (isUnmounted) return;

      updateBuffer();

      draw();
    }
  });

  onUnmounted(() => {
    isUnmounted = true;
    unsubscribeOnAction();
    window.removeEventListener('resize', handleResize);
    window.removeEventListener('mousemove', handleMouseMove);
    window.removeEventListener('mouseup', handleMouseUp);
    if (mountedCanvas) {
      mountedCanvas.removeEventListener('mousedown', handleMouseDown);
      mountedCanvas.removeEventListener('wheel', handleWheel);
      mountedCanvas = null;
    }
    cancelAnimationFrame(animationFrame);
  });

  return {
    canvasRef,
    hoveredPixel: computed(() => store.hoveredPixel),
    mousePos,
    hoveredPixelData: computed(() => store.hoveredPixelData),
    formatDate
  };
}
