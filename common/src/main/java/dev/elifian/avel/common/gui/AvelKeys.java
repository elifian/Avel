package dev.elifian.avel.common.gui;

import com.mojang.blaze3d.platform.InputConstants;
import java.util.List;
import java.util.ServiceLoader;
import net.minecraft.client.KeyMapping;
//#if MC >= 26.3
//$$ import dev.elifian.avel.common.Avel;
//#endif
//#if MC < 26.3
import dev.elifian.avel.common.mixin.access.KeyMappingAccessor;
import java.util.Collections;
import java.util.Map;
//#endif

public final class AvelKeys {
//#if MC >= 26.3
    //$$ public static final KeyMapping.Category CATEGORY = KeyMapping.Category.register(Avel.id("avel"));
//#else
    public static final String CATEGORY = "key.categories.avel";
//#endif
    private static final AvelKeyFactory FACTORY = ServiceLoader.load(AvelKeyFactory.class).findFirst().orElseGet(AvelKeyFactory.Vanilla::new);
    public static final KeyMapping OPEN_PACKS = createUnboundKey("avel.key.options");
    public static final KeyMapping TOGGLE_PROFILER = createUnboundKey("avel.key.profiler");
    public static final KeyMapping RECORD_PROFILE = createUnboundKey("avel.key.profiler_record");
    public static final KeyMapping PIPELINE = createUnboundKey("avel.key.pipeline");
    public static final KeyMapping TOGGLE_SHADERS = createKey("avel.key.toggle", InputConstants.KEY_K);
    public static final KeyMapping RELOAD_PACK = createKey("avel.key.reload", InputConstants.KEY_R);
    public static final KeyMapping NEXT_PACK = createAltCombo("avel.key.next_pack", InputConstants.KEY_DOWN);
    public static final KeyMapping PREVIOUS_PACK = createAltCombo("avel.key.previous_pack", InputConstants.KEY_UP);
    public static final KeyMapping PREVIEW = createScreenKey("avel.key.preview", InputConstants.KEY_Q);
    public static final KeyMapping TOGGLE_MENU_BUTTON = createScreenKey("avel.key.menu_button", InputConstants.KEY_END);
    public static final List<KeyMapping> ALL = List.of(OPEN_PACKS, PIPELINE, TOGGLE_PROFILER, RECORD_PROFILE, TOGGLE_SHADERS, RELOAD_PACK, NEXT_PACK, PREVIOUS_PACK, PREVIEW, TOGGLE_MENU_BUTTON);

    private AvelKeys() {
    }

    private static KeyMapping createUnboundKey(String name) {
        return createKey(name, InputConstants.UNKNOWN.getValue());
    }

    private static KeyMapping createAltCombo(String name, int key) {
//#if MC < 26.3
        addCategoryToVanillaSortOrder();
//#endif
        return FACTORY.createAltCombo(name, key, CATEGORY);
    }

    private static KeyMapping createScreenKey(String name, int key) {
//#if MC < 26.3
        addCategoryToVanillaSortOrder();
//#endif
        return FACTORY.createScreenKey(name, key, CATEGORY);
    }

    private static KeyMapping createKey(String name, int key) {
//#if MC < 26.3
        addCategoryToVanillaSortOrder();
//#endif
        return new KeyMapping(name, InputConstants.Type.KEYSYM, key, CATEGORY);
    }

//#if MC < 26.3
    private static void addCategoryToVanillaSortOrder() {
        Map<String, Integer> sortOrder = KeyMappingAccessor.avel$categorySortOrder();
        if (!sortOrder.containsKey(CATEGORY)) sortOrder.put(CATEGORY, Collections.max(sortOrder.values()) + 1);
    }
//#endif
}
