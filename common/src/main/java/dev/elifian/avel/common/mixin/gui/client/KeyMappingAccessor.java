//#file-if MC < 26.3
package dev.elifian.avel.common.mixin.gui.client;

import java.util.Map;
import net.minecraft.client.KeyMapping;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(KeyMapping.class)
public interface KeyMappingAccessor {
    @Accessor("CATEGORY_SORT_ORDER")
    static Map<String, Integer> avel$categorySortOrder() {
        throw new AssertionError();
    }
}
