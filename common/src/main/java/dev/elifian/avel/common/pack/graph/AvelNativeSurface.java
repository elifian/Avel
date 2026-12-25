package dev.elifian.avel.common.pack.graph;

import dev.elifian.avel.common.api.surface.AvelGbufferChannel;
import dev.elifian.avel.common.api.surface.AvelGbufferLayout;
import dev.elifian.avel.common.api.surface.AvelSurfaceEncoding;
import dev.elifian.avel.common.api.surface.AvelSurfaceField;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Resource;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.ResourceKind;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.SurfaceChannel;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.SurfaceField;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.SymbolId;
import dev.elifian.avel.common.shader.ir.AvelShaderModule;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * What the targets of a native pack hold, as mod hooks see it. {@code targets.get(n)} is the target behind colorTarget n of
 * {@code layout}: colorTarget 0 is the target that holds the colour of the surface, the others follow in declaration order.
 * Entry 0 is null when no target declares {@code surface(color)}, {@code surface(gamma_color)} or {@code surface(albedo)}.
 */
public record AvelNativeSurface(AvelGbufferLayout layout, List<SymbolId> targets) {
    private static final String ORIGIN = "avel";
    private static final int COLOUR_TARGET = 0;

    /** The surface the targets of {@code modules} declare; the checker already guarantees every field has one target. */
    public static AvelNativeSurface of(Collection<AvelShaderModule> modules) {
        List<Resource> holders = new ArrayList<>();
        Resource colour = null;
        for (AvelShaderModule module : modules) {
            for (Resource resource : module.resources()) {
                if (resource.kind() != ResourceKind.TARGET || resource.surface().isEmpty()) continue;
                if (holdsColour(resource)) colour = resource;
                else holders.add(resource);
            }
        }
        List<SymbolId> targets = new ArrayList<>();
        targets.add(colour == null ? null : colour.id());
        Map<AvelSurfaceField, AvelGbufferChannel> channels = new EnumMap<>(AvelSurfaceField.class);
        boolean isForwardLit = true;
        boolean isLinear = false;
        if (colour != null) holders.add(0, colour);
        for (Resource holder : holders) {
            int colorTarget = holder == colour ? COLOUR_TARGET : targets.size();
            if (holder != colour) targets.add(holder.id());
            for (SurfaceChannel channel : holder.surface()) {
                isForwardLit &= channel.field() != SurfaceField.ALBEDO;
                isLinear |= channel.field() == SurfaceField.COLOR;
                AvelSurfaceField field = field(channel.field());
                channels.put(field, new AvelGbufferChannel(field, colorTarget, channel.components(), encoding(channel.field(), holder.format()), false));
            }
        }
        return new AvelNativeSurface(new AvelGbufferLayout(channels, isForwardLit, isLinear, ORIGIN), Collections.unmodifiableList(targets));
    }

    /** The target behind colorTarget, or null when no target stands there. */
    public SymbolId targetOf(int colorTarget) {
        return colorTarget < this.targets.size() ? this.targets.get(colorTarget) : null;
    }

    private static boolean holdsColour(Resource resource) {
        for (SurfaceChannel channel : resource.surface()) {
            if (channel.field().isColour()) return true;
        }
        return false;
    }

    private static AvelSurfaceField field(SurfaceField field) {
        return switch (field) {
            case COLOR, GAMMA_COLOR, ALBEDO -> AvelSurfaceField.ALBEDO;
            case NORMAL -> AvelSurfaceField.NORMAL;
            case LIGHTMAP -> AvelSurfaceField.LIGHTMAP;
            case MATERIAL -> AvelSurfaceField.MATERIAL_ID;
            case EMISSION -> AvelSurfaceField.EMISSION;
            case SPECULAR -> AvelSurfaceField.SPECULAR;
        };
    }

    /* A material id is stored as id / 255 in normalized formats and as the id itself in float ones. */
    private static AvelSurfaceEncoding encoding(SurfaceField field, String format) {
        return switch (field) {
            case NORMAL -> AvelSurfaceEncoding.SIGNED_UNORM;
            case MATERIAL -> format.contains("F") ? AvelSurfaceEncoding.RAW : AvelSurfaceEncoding.UNORM8_ID;
            default -> AvelSurfaceEncoding.RAW;
        };
    }
}
