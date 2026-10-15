package dev.elifian.chaoslumen.common.runtime.uniform.world;

import dev.elifian.chaoslumen.common.api.control.LumenSceneValue;
import dev.elifian.chaoslumen.common.runtime.control.scene.LumenSceneControlImpl;
import dev.elifian.chaoslumen.common.runtime.uniform.LumenFrameWriter;
import dev.elifian.chaoslumen.common.world.LumenWorld;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.dimension.DimensionType;

public final class LumenDimensionUniforms {
    private static final int NETHER_ID = -1;
    private static final int OVERWORLD_ID = 0;
    private static final int END_ID = 1;
    private static final int HEIGHT_WITHOUT_LEVEL = 256;
    private static final int NO_BAKED_SHADE = 0;
    private static final int DIRECTIONAL_BAKED_SHADE = 1;
    private static final int CONSTANT_BAKED_SHADE = 2;

    private final LumenSceneControlImpl scene;

    public LumenDimensionUniforms(LumenSceneControlImpl scene) {
        this.scene = scene;
    }

    public void write(LumenFrameWriter frame, ClientLevel level) {
        if (level == null) {
            writeWithoutLevel(frame);
            return;
        }
        DimensionType type = level.dimensionType();
        frame.integer("bedrockLevel", type.minY());
        frame.integer("heightLimit", type.height());
        frame.integer("logicalHeightLimit", type.logicalHeight());
        frame.flag("hasSkylight", type.hasSkyLight());
        frame.flag("hasCeiling", type.hasCeiling());
        frame.integer("dimension", dimensionId(level));
        frame.integer("lumenBakedShade", !LumenWorld.hasDirectionalShading() ? NO_BAKED_SHADE
                : level.effects().constantAmbientLight() ? CONSTANT_BAKED_SHADE : DIRECTIONAL_BAKED_SHADE);
        writeAmbientLight(frame, type.ambientLight());
    }

    private void writeWithoutLevel(LumenFrameWriter frame) {
        frame.integer("bedrockLevel", 0);
        frame.integer("heightLimit", HEIGHT_WITHOUT_LEVEL);
        frame.integer("logicalHeightLimit", HEIGHT_WITHOUT_LEVEL);
        frame.flag("hasSkylight", true);
        frame.flag("hasCeiling", false);
        frame.integer("dimension", OVERWORLD_ID);
        frame.integer("lumenBakedShade", NO_BAKED_SHADE);
        writeAmbientLight(frame, 0.0f);
    }

    private void writeAmbientLight(LumenFrameWriter frame, float vanillaAmbientLight) {
        frame.scalar("ambientLight", this.scene.applyFloat(LumenSceneValue.AMBIENT_LIGHT, vanillaAmbientLight));
    }

    private static int dimensionId(ClientLevel level) {
        if (Level.NETHER.equals(level.dimension())) {
            return NETHER_ID;
        }
        return Level.END.equals(level.dimension()) ? END_ID : OVERWORLD_ID;
    }
}
