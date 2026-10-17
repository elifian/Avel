package dev.elifian.avel.common.gui;

import com.mojang.blaze3d.platform.InputConstants;
import dev.elifian.avel.common.mixin.gui.client.KeyMappingAccessor;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.ServiceLoader;
import net.minecraft.client.KeyMapping;
import org.lwjgl.glfw.GLFW;

public final class AvelKeys {
    public static final String CATEGORY = "key.categories.avel";
    private static final AvelKeyFactory FACTORY = ServiceLoader.load(AvelKeyFactory.class)
            .findFirst()
            .orElseGet(AvelKeyFactory.Vanilla::new);
    public static final KeyMapping OPEN_PACKS = createUnboundKey("avel.key.options");
    public static final KeyMapping TOGGLE_PROFILER = createUnboundKey("avel.key.profiler");
    public static final KeyMapping RECORD_PROFILE = createUnboundKey("avel.key.profiler_record");
    public static final KeyMapping TOGGLE_SHADERS = createKey("avel.key.toggle", GLFW.GLFW_KEY_K);
    public static final KeyMapping RELOAD_PACK = createKey("avel.key.reload", GLFW.GLFW_KEY_R);
    public static final KeyMapping NEXT_PACK = createAltCombo("avel.key.next_pack", GLFW.GLFW_KEY_DOWN);
    public static final KeyMapping PREVIOUS_PACK = createAltCombo("avel.key.previous_pack", GLFW.GLFW_KEY_UP);
    public static final List<KeyMapping> ALL = List.of(OPEN_PACKS, TOGGLE_PROFILER, RECORD_PROFILE, TOGGLE_SHADERS,
            RELOAD_PACK, NEXT_PACK, PREVIOUS_PACK);

    private AvelKeys() {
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
        Map<String, Integer> sortOrder = KeyMappingAccessor.avel$categorySortOrder();
        if (!sortOrder.containsKey(CATEGORY)) {
            sortOrder.put(CATEGORY, Collections.max(sortOrder.values()) + 1);
        }
    }
}
