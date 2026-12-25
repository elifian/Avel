package dev.elifian.avel.common.runtime.material;

import dev.elifian.avel.common.api.object.AvelObjectEffect;
import org.joml.Vector4f;
import org.joml.Vector4fc;

public record AvelObjectDrawEffects(Vector4fc glow, Vector4fc outline, Vector4fc dissolve, Vector4fc dissolveEdge) {
    // JOML's no-argument Vector4f has w = 1, which shaders read as a full glow, outline and edge.
    private static final Vector4fc OFF = new Vector4f(0.0f);
    public static final AvelObjectDrawEffects NONE = new AvelObjectDrawEffects(OFF, OFF, OFF, OFF);

    private static final float FULL_EDGE_GLOW = 1.0f;
    private static final float UNUSED = 0.0f;

    public AvelObjectDrawEffects withWeighted(AvelObjectEffect effect, float weight) {
        if (effect instanceof AvelObjectEffect.Glow glow) {
            return new AvelObjectDrawEffects(new Vector4f(glow.red(), glow.green(), glow.blue(), glow.strength() * weight), this.outline, this.dissolve, this.dissolveEdge);
        }
        if (effect instanceof AvelObjectEffect.Outline outline) {
            return new AvelObjectDrawEffects(this.glow, new Vector4f(outline.red(), outline.green(), outline.blue(), outline.width() * weight), this.dissolve, this.dissolveEdge);
        }
        AvelObjectEffect.Dissolve dissolve = (AvelObjectEffect.Dissolve) effect;
        return new AvelObjectDrawEffects(this.glow, this.outline, new Vector4f(dissolve.progress() * weight, dissolve.edgeWidth(), UNUSED, UNUSED), new Vector4f(dissolve.edgeRed(), dissolve.edgeGreen(), dissolve.edgeBlue(), FULL_EDGE_GLOW));
    }
}
