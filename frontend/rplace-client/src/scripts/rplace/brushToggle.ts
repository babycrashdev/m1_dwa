import { watch, computed } from 'vue';
import { useBrushPanelStore } from '../../stores/rplace/brushPanel';
import { useRPlaceStore } from '../../stores/rplace';
import { storeToRefs } from 'pinia';

export function useBrushToggle(shape: 'square' | 'circle' = 'square') {
  const brushStore = useBrushPanelStore();
  const rplaceStore = useRPlaceStore();
  const { isBrushActive, brushShape } = storeToRefs(brushStore);

  const hasCapital = computed(() => rplaceStore.hasCapital);
  const isActive = computed(() => hasCapital.value && isBrushActive.value && brushShape.value === shape);

  const toggle = () => {
    if (!hasCapital.value) {
      rplaceStore.triggerSoldePannel("Posez d'abord votre Capitale (1 pixel) !");
      return;
    }

    if (isBrushActive.value && brushShape.value === shape) {
      isBrushActive.value = false;
    } else {
      isBrushActive.value = true;
      brushStore.handleShapeChange(shape);
    }
  };

  watch(isBrushActive, (newValue) => {
    if (!newValue) {
      brushStore.brushSize = 0;
    }
  });

  watch(hasCapital, (val) => {
    if (!val && isBrushActive.value) {
      isBrushActive.value = false;
    }
  });

  return {
    isActive,
    hasCapital,
    toggle
  };
}
