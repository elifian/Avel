package dev.elifian.avel.common.api.example.terrain;

import dev.elifian.avel.common.api.AvelApi;
import dev.elifian.avel.common.api.chunk.AvelChunkSectionTransformProvider;
import dev.elifian.avel.common.api.chunk.AvelChunkTransform;
import dev.elifian.avel.common.api.event.AvelListener;
import dev.elifian.avel.common.api.example.AvelExample;
import dev.elifian.chaoslib.common.api.tick.ChaosTicks;
import net.minecraft.client.Minecraft;
import net.minecraft.core.SectionPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4d;

/**
 * Lifts the 16x16x16 section in front of the player when the example is turned on and lets it bob and turn in place,
 * like a ship or a contraption mod moving chunk sections. Works with vanilla terrain, Sodium and Embeddium.
 */
public final class AvelExampleFloatingSection implements AvelExample {
    private static final double SECTIONS_AHEAD = 2.0;
    private static final double SECTION_SIZE = 16.0;
    private static final double HALF_SECTION = SECTION_SIZE / 2.0;
    private static final double LIFT = 6.0;
    private static final double BOB = 1.5;
    private static final double BOB_SECONDS = 4.0;
    private static final double TURN_SECONDS = 40.0;
    private static final double TICKS_PER_SECOND = 20.0;

    private final Matrix4d model = new Matrix4d();
    private final Matrix4d previousModel = new Matrix4d();
    private final AvelChunkSectionTransformProvider provider = this::transform;
    private final AvelListener frames = new AvelListener() {
        @Override
        public void frameBegin(float partialTick) {
            move(partialTick);
        }
    };
    private SectionPos section;
    private AvelChunkTransform transform;

    @Override
    public String id() {
        return "floating_section";
    }

    @Override
    public void enable(AvelApi api) {
        Player player = Minecraft.getInstance().player;
        if (player == null) return;
        Vec3 ahead = player.getForward().multiply(1.0, 0.0, 1.0).normalize().scale(SECTIONS_AHEAD * SECTION_SIZE);
        this.section = SectionPos.of(player.position().add(ahead).add(0.0, -SECTION_SIZE, 0.0));
        this.model.identity();
        move(0.0f);
        api.registerListener(this.frames);
        api.chunkTransforms().register(this.provider);
    }

    @Override
    public void disable(AvelApi api) {
        api.chunkTransforms().unregister(this.provider);
        api.unregisterListener(this.frames);
        this.section = null;
        this.transform = null;
    }

    private AvelChunkTransform transform(SectionPos section) {
        return section.equals(this.section) ? this.transform : null;
    }

    private void move(float partialTick) {
        if (this.section == null) {
            return;
        }
        double seconds = ChaosTicks.client(partialTick) / TICKS_PER_SECOND;
        double centerX = this.section.minBlockX() + HALF_SECTION;
        double centerY = this.section.minBlockY() + HALF_SECTION;
        double centerZ = this.section.minBlockZ() + HALF_SECTION;
        this.previousModel.set(this.model);
        this.model.translation(centerX, centerY + LIFT + BOB * Math.sin(seconds * Math.PI * 2.0 / BOB_SECONDS), centerZ)
                .rotateY(seconds * Math.PI * 2.0 / TURN_SECONDS)
                .translate(-centerX, -centerY, -centerZ);
        this.transform = AvelChunkTransform.moving(this.model, this.previousModel);
    }
}
