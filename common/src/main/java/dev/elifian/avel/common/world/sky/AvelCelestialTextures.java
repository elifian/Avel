//#file-if MC >= 26.3
package dev.elifian.avel.common.world.sky;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import dev.elifian.avel.common.world.hook.AvelSceneHooks;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.resources.Identifier;

public final class AvelCelestialTextures {
    private static final int QUAD_VERTICES = 4;
    private static final int MOON_PHASES = 8;
    private static final int MOON_COLUMNS = 4;
    private static final int MOON_ROWS = 2;

    private static GpuBuffer sunQuad;
    private static GpuBuffer moonPhases;
    private static AbstractTexture activeTexture;
    private static GpuBuffer activeQuads;

    private AvelCelestialTextures() {
    }

    public static void beginSun() {
        Identifier texture = AvelSceneHooks.sunTexture(null);
        if (texture != null) {
            if (sunQuad == null) sunQuad = upload("Avel sun quad", QUAD_VERTICES, AvelCelestialTextures::addSunQuad);
            activate(texture, sunQuad);
        }
    }

    public static void beginMoon() {
        Identifier texture = AvelSceneHooks.moonTexture(null);
        if (texture != null) {
            if (moonPhases == null) {
                moonPhases = upload("Avel moon phases", MOON_PHASES * QUAD_VERTICES, AvelCelestialTextures::addMoonPhases);
            }
            activate(texture, moonPhases);
        }
    }

    public static void end() {
        activeTexture = null;
        activeQuads = null;
    }

    public static AbstractTexture texture() {
        return activeTexture;
    }

    public static GpuBuffer quads() {
        return activeQuads;
    }

    private static void activate(Identifier texture, GpuBuffer quads) {
        activeTexture = Minecraft.getInstance().getTextureManager().getTexture(texture);
        activeQuads = quads;
    }

    private static GpuBuffer upload(String label, int vertices, QuadWriter writer) {
        try (ByteBufferBuilder bytes = ByteBufferBuilder.exactlySized(vertices * DefaultVertexFormat.POSITION_TEX.getVertexSize())) {
            BufferBuilder builder = new BufferBuilder(bytes, PrimitiveTopology.QUADS, DefaultVertexFormat.POSITION_TEX);
            writer.write(builder);
            try (MeshData mesh = builder.buildOrThrow()) {
                return RenderSystem.getDevice().createBuffer(() -> label, GpuBuffer.USAGE_VERTEX, mesh.vertexBuffer());
            }
        }
    }

    private static void addSunQuad(BufferBuilder builder) {
        builder.addVertex(-1.0F, 0.0F, -1.0F).setUv(0.0F, 0.0F);
        builder.addVertex(1.0F, 0.0F, -1.0F).setUv(1.0F, 0.0F);
        builder.addVertex(1.0F, 0.0F, 1.0F).setUv(1.0F, 1.0F);
        builder.addVertex(-1.0F, 0.0F, 1.0F).setUv(0.0F, 1.0F);
    }

    private static void addMoonPhases(BufferBuilder builder) {
        for (int phase = 0; phase < MOON_PHASES; phase++) {
            float u0 = (float) (phase % MOON_COLUMNS) / MOON_COLUMNS;
            float v0 = (float) (phase / MOON_COLUMNS % MOON_ROWS) / MOON_ROWS;
            float u1 = u0 + 1.0F / MOON_COLUMNS;
            float v1 = v0 + 1.0F / MOON_ROWS;
            builder.addVertex(-1.0F, 0.0F, -1.0F).setUv(u1, v1);
            builder.addVertex(1.0F, 0.0F, -1.0F).setUv(u0, v1);
            builder.addVertex(1.0F, 0.0F, 1.0F).setUv(u0, v0);
            builder.addVertex(-1.0F, 0.0F, 1.0F).setUv(u1, v0);
        }
    }

    @FunctionalInterface
    private interface QuadWriter {
        void write(BufferBuilder builder);
    }
}
