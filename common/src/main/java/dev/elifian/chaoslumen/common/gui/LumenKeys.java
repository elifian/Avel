package dev.elifian.chaoslumen.common.gui;

import com.mojang.blaze3d.platform.InputConstants;
import dev.elifian.chaoslumen.common.mixin.gui.client.KeyMappingAccessor;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.ServiceLoader;
import net.minecraft.client.KeyMapping;
import org.lwjgl.glfw.GLFW;

public final class LumenKeys {
    public static final String CATEGORY = "key.categories.chaoslumen";
    private static final LumenKeyFactory FACTORY = ServiceLoader.load(LumenKeyFactory.class)
            .findFirst()
            .orElseGet(LumenKeyFactory.Vanilla::new);
    public static final KeyMapping OPEN_PACKS = createUnboundKey("chaoslumen.key.options");
    public static final KeyMapping TOGGLE_PROFILER = createUnboundKey("chaoslumen.key.profiler");
    public static final KeyMapping RECORD_PROFILE = createUnboundKey("chaoslumen.key.profiler_record");
    public static final KeyMapping TOGGLE_SHADERS = createKey("chaoslumen.key.toggle", GLFW.GLFW_KEY_K);
    public static final KeyMapping RELOAD_PACK = createKey("chaoslumen.key.reload", GLFW.GLFW_KEY_R);
    public static final KeyMapping NEXT_PACK = createAltCombo("chaoslumen.key.next_pack", GLFW.GLFW_KEY_DOWN);
    public static final KeyMapping PREVIOUS_PACK = createAltCombo("chaoslumen.key.previous_pack", GLFW.GLFW_KEY_UP);
    public static final List<KeyMapping> ALL = List.of(OPEN_PACKS, TOGGLE_PROFILER, RECORD_PROFILE, TOGGLE_SHADERS,
            RELOAD_PACK, NEXT_PACK, PREVIOUS_PACK);

    private LumenKeys() {
    }

    private static KeyMapping createUnboundKey(String name) {
        return createKey(name, InputConstants.UNKNOWN.getValue());
    }

    private static KeyMapping createAltCombo(String name, int key) {
        addCategoryToVanillaSortOrder();
        return FACTORY.createAltCombo(name, key, CATEGORY);
    }

    private static KeyMapping createKey(String name, int key) {
        addCategoryToVanillaSortOrder();
        return new KeyMapping(name, InputConstants.Type.KEYSYM, key, CATEGORY);
    }

    private static void addCategoryToVanillaSortOrder() {
        Map<String, Integer> sortOrder = KeyMappingAccessor.chaoslumen$categorySortOrder();
        if (!sortOrder.containsKey(CATEGORY)) {
            sortOrder.put(CATEGORY, Collections.max(sortOrder.values()) + 1);
        }
    }
}
