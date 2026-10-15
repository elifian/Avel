package dev.elifian.chaoslumen.common.runtime.post;

import com.google.gson.JsonSyntaxException;
import com.mojang.blaze3d.pipeline.RenderTarget;
import dev.elifian.chaoslumen.common.ChaosLumen;
import java.io.IOException;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.PostChain;
import net.minecraft.resources.ResourceLocation;

public final class LumenPostChains {
    private final Map<ResourceLocation, LoadedChain> chainsByLocation = new HashMap<>();
    private final Set<ResourceLocation> failedLocations = new HashSet<>();
    private final Consumer<String> problemReporter;

    public LumenPostChains(Consumer<String> problemReporter) {
        this.problemReporter = problemReporter;
    }

    static float frameTime() {
        Minecraft minecraft = Minecraft.getInstance();
//#if MC >= 1.21.1
        return minecraft.getTimer().getGameTimeDeltaTicks();
//#else
        //$$ return minecraft.getFrameTime();
//#endif
    }

    boolean process(ResourceLocation location) {
        LoadedChain loaded = loadedChain(location);
        if (loaded == null) {
            return false;
        }
        loaded.matchMainTargetSize();
        loaded.chain.process(frameTime());
        return true;
    }

    void close() {
        this.chainsByLocation.values().forEach(loaded -> loaded.chain.close());
        this.chainsByLocation.clear();
        this.failedLocations.clear();
    }

    private LoadedChain loadedChain(ResourceLocation location) {
        LoadedChain loaded = this.chainsByLocation.get(location);
        if (loaded != null || this.failedLocations.contains(location)) {
            return loaded;
        }
        loaded = load(location);
        if (loaded == null) {
            this.failedLocations.add(location);
            return null;
        }
        this.chainsByLocation.put(location, loaded);
        return loaded;
    }

    private LoadedChain load(ResourceLocation location) {
        Minecraft minecraft = Minecraft.getInstance();
        RenderTarget main = minecraft.getMainRenderTarget();
        try {
            PostChain chain = new PostChain(minecraft.getTextureManager(), minecraft.getResourceManager(), main,
                    location);
            chain.resize(main.width, main.height);
            return new LoadedChain(chain, main.width, main.height);
        } catch (IOException | JsonSyntaxException exception) {
            ChaosLumen.LOGGER.error("Post chain {} failed to load", location, exception);
            this.problemReporter.accept("Post effect chain " + location + " failed to load: " + exception.getMessage());
            return null;
        }
    }

    private static final class LoadedChain {
        final PostChain chain;
        int width;
        int height;

        LoadedChain(PostChain chain, int width, int height) {
            this.chain = chain;
            this.width = width;
            this.height = height;
        }

        void matchMainTargetSize() {
            RenderTarget main = Minecraft.getInstance().getMainRenderTarget();
            if (main.width == this.width && main.height == this.height) {
                return;
            }
            this.chain.resize(main.width, main.height);
            this.width = main.width;
            this.height = main.height;
        }
    }
}
