package dev.elifian.chaoslumen.common.api.hand;

import dev.elifian.chaoslumen.common.api.control.LumenOverride;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.Item;

/**
 * First-person hands: projection, depth range and scale overrides, hiding a hand and mod-drawn held items.
 *
 * <p>Numeric values are {@link LumenOverride}s: they blend from the value below with the override's fade weight and
 * are listed in the player's mod override settings ({@code hand:FOV}, …). Hiding and item renderers are per owner and
 * removed by {@link #clear(String)} (also called by {@code LumenApi.clearOverrides}). Projection, depth range and scale
 * apply while a pack draws the hands; hiding and item renderers also apply to vanilla rendering. Render thread
 * only.</p>
 */
public interface LumenHandControl {
    /** Overrides a hand {@code value}; replaces an earlier override of the same owner for it. */
    void set(LumenOverride override, LumenHandValue value, float amount);

    /** Fades out the override of {@code owner} for {@code value}. */
    void clear(String owner, LumenHandValue value);

    /** Hides ({@code true}) or shows again the arm and item of {@code hand}; a hand is hidden while any owner hides it. */
    void setHidden(String owner, InteractionHand hand, boolean isHidden);

    /** Whether some owner hides {@code hand}. */
    boolean isHidden(InteractionHand hand);

    /**
     * Draws held {@code item}s with {@code renderer} instead of vanilla; for one item the most recently set renderer of
     * any owner wins.
     */
    void setItemRenderer(String owner, Item item, LumenHandItemRenderer renderer);

    /** Removes the renderer of {@code owner} for {@code item}. */
    void removeItemRenderer(String owner, Item item);

    /** Fades out every hand override of {@code owner} and removes its hidden hands and item renderers. */
    void clear(String owner);

    /** Current value of {@code value} after overrides, blended over {@code base} (the value without overrides). */
    float current(LumenHandValue value, float base);
}
