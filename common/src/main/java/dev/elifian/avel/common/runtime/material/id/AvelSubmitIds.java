//#file-if MC >= 26.3
package dev.elifian.avel.common.runtime.material.id;

import java.util.AbstractList;
import java.util.List;
import java.util.RandomAccess;
import net.minecraft.client.renderer.feature.submit.SubmitNode;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.world.item.Item;

public final class AvelSubmitIds {
    private static final PreparingSubmits PREPARING = new PreparingSubmits();

    private AvelSubmitIds() {
    }

    public static List<?> preparing(List<?> submits) {
        PREPARING.submits = submits;
        return PREPARING;
    }

    public static void endPreparing() {
        PREPARING.submits = List.of();
        AvelMaterialIds.endPrepare();
    }

    public interface Carrier {
        AvelDrawIds avel$drawIds();
    }

    public interface RenderedItem {
        Item avel$item();

        void avel$setItem(Item item);
    }

    public interface DrawGroup {
        AvelDrawIds avel$drawIds(int draw);

        RenderType avel$renderType(int draw);
    }

    private static final class PreparingSubmits extends AbstractList<Object> implements RandomAccess {
        private List<?> submits = List.of();

        @Override
        public Object get(int index) {
            SubmitNode submit = (SubmitNode) this.submits.get(index);
            AvelMaterialIds.prepareSubmit(submit);
            return submit;
        }

        @Override
        public int size() {
            return this.submits.size();
        }
    }
}
