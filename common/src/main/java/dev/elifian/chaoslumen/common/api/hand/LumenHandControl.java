package dev.elifian.chaoslumen.common.api.hand;

import dev.elifian.chaoslib.common.api.ChaosApi;
import dev.elifian.chaoslumen.common.api.control.LumenOverride;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.Item;

/**
 * Controls first-person hand projection, visibility, and custom held-item rendering. Numeric values use normal
 * override blending; visibility and custom renderers also work without a pack.
 */
@ChaosApi.Since("0.1.0")
public interface LumenHandControl {
    void set(LumenOverride override, LumenHandValue value, float amount);

    void clear(String owner, LumenHandValue value);

    /** Hides (true) or shows again the arm and item of hand; a hand is hidden while any owner hides it. */
    void setHidden(String owner, InteractionHand hand, boolean isHidden);

    boolean isHidden(InteractionHand hand);

    /**
     * Draws held items with renderer instead of vanilla; for one item the most recently set renderer of
     * any owner wins.
     */
    void setItemRenderer(String owner, Item item, LumenHandItemRenderer renderer);

    void removeItemRenderer(String owner, Item item);

    /** Fades out every hand override of owner and removes its hidden hands and item renderers. */
    void clear(String owner);

    /** Current value of value after overrides, blended over base (the value without overrides). */
    float current(LumenHandValue value, float base);
}
