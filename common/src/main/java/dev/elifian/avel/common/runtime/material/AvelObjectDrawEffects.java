package dev.elifian.avel.common.runtime.material;

import dev.elifian.avel.common.api.object.AvelObjectEffect;
import org.joml.Vector4f;
import org.joml.Vector4fc;

public record AvelObjectDrawEffects(Vector4fc glow, Vector4fc outline, Vector4fc dissolve, Vector4fc dissolveEdge) {
    public static final AvelObjectDrawEffects NONE = new AvelObjectDrawEffects(new Vector4f(), new Vector4f(),
            new Vector4f(), new Vector4f());

    private static final float FULL_EDGE_GLOW = 1.0f;
    private static final float UNUSED = 0.0f;

    public AvelObjectDrawEffects withWeighted(AvelObjectEffect effect, float weight) {
        if (effect instanceof AvelObjectEffect.Glow glow) {
            return new AvelObjectDrawEffects(new Vector4f(glow.red(), glow.green(), glow.blue(),
                    glow.strength() * weight), this.outline, this.dissolve, this.dissolveEdge);
        }
        if (effect instanceof AvelObjectEffect.Outline outline) {
            return new AvelObjectDrawEffects(this.glow, new Vector4f(outline.red(), outline.green(), outline.blue(),
                    outline.width() * weight), this.dissolve, this.dissolveEdge);
        }
        AvelObjectEffect.Dissolve dissolve = (AvelObjectEffect.Dissolve) effect;
        return new AvelObjectDrawEffects(this.glow, this.outline,
                new Vector4f(dissolve.progress() * weight, dissolve.edgeWidth(), UNUSED, UNUSED),
                new Vector4f(dissolve.edgeRed(), dissolve.edgeGreen(), dissolve.edgeBlue(), FULL_EDGE_GLOW));
    }
}
