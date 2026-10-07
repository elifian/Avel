package dev.elifian.chaoslumen.common.runtime.material;

import dev.elifian.chaoslumen.common.api.object.LumenObjectEffect;
import org.joml.Vector4f;
import org.joml.Vector4fc;

public record LumenObjectDrawEffects(Vector4fc glow, Vector4fc outline, Vector4fc dissolve, Vector4fc dissolveEdge) {
    public static final LumenObjectDrawEffects NONE = new LumenObjectDrawEffects(new Vector4f(), new Vector4f(),
            new Vector4f(), new Vector4f());

    private static final float FULL_EDGE_GLOW = 1.0f;
    private static final float UNUSED = 0.0f;

    public LumenObjectDrawEffects withWeighted(LumenObjectEffect effect, float weight) {
        if (effect instanceof LumenObjectEffect.Glow glow) {
            return new LumenObjectDrawEffects(new Vector4f(glow.red(), glow.green(), glow.blue(),
                    glow.strength() * weight), this.outline, this.dissolve, this.dissolveEdge);
        }
        if (effect instanceof LumenObjectEffect.Outline outline) {
            return new LumenObjectDrawEffects(this.glow, new Vector4f(outline.red(), outline.green(), outline.blue(),
                    outline.width() * weight), this.dissolve, this.dissolveEdge);
        }
        LumenObjectEffect.Dissolve dissolve = (LumenObjectEffect.Dissolve) effect;
        return new LumenObjectDrawEffects(this.glow, this.outline,
                new Vector4f(dissolve.progress() * weight, dissolve.edgeWidth(), UNUSED, UNUSED),
                new Vector4f(dissolve.edgeRed(), dissolve.edgeGreen(), dissolve.edgeBlue(), FULL_EDGE_GLOW));
    }
}
