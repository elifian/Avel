package dev.elifian.avel.common.runtime.region;

import dev.elifian.avel.common.Avel;
import dev.elifian.avel.common.api.pass.AvelStage;
import dev.elifian.avel.common.api.region.AvelRegionOverlay;
import dev.elifian.avel.common.api.region.AvelRegionPassPolicy;
import dev.elifian.avel.common.api.region.AvelRegionRenderer;
import dev.elifian.avel.common.api.region.AvelRegionView;
import dev.elifian.avel.common.api.region.AvelRegions;
import dev.elifian.avel.common.runtime.host.AvelWorldFrame;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public final class AvelRegionsImpl implements AvelRegions {
    private static final List<String> DEFAULT_SKIPPED_NAMES = List.of("reflect", "ssr", "ray", "ssao", "bloom", "spark", "heat");

    private final Map<String, AvelRegionRenderer> renderers = new LinkedHashMap<>();
    private final Map<String, AvelRegionPassPolicy> policies = new HashMap<>();
    private final Map<String, AvelRegionOverlay> overlays = new LinkedHashMap<>();
    private AvelRegionHost host;
    private String callbackOwner;
    private boolean drawingOverlays;

    public void attach(AvelRegionHost host) {
        this.host = host;
    }

    public void detach(AvelRegionHost host) {
        if (this.host == host) this.host = null;
    }

    public boolean hasRenderers() {
        return this.host != null && !this.renderers.isEmpty();
    }

    public void render(float partialTick) {
        if (!hasRenderers()) return;
        for (String owner : new ArrayList<>(this.renderers.keySet())) renderOwner(owner, partialTick);
    }

    public void drawOverlays() {
        if (this.host == null || this.overlays.isEmpty()) return;
        this.drawingOverlays = true;
        try {
            for (Map.Entry<String, AvelRegionOverlay> entry : new ArrayList<>(this.overlays.entrySet())) {
                drawOverlay(entry.getKey(), entry.getValue());
            }
        } finally {
            this.drawingOverlays = false;
        }
    }

    public boolean isDrawingOverlays() {
        return this.drawingOverlays;
    }

    public boolean skipsInRegion(String owner, String pass, AvelStage stage) {
        AvelRegionPassPolicy policy = this.policies.get(owner);
        if (policy != null) return policy.skipsInRegion(pass, stage);
        String lowerCase = pass.toLowerCase(Locale.ROOT);
        for (String name : DEFAULT_SKIPPED_NAMES) if (lowerCase.contains(name)) return true;
        return false;
    }

    @Override
    public boolean isSupported() {
        return this.host != null;
    }

    @Override
    public void register(String owner, AvelRegionRenderer renderer) {
        this.renderers.put(owner, renderer);
    }

    @Override
    public void unregister(String owner) {
        this.renderers.remove(owner);
        this.overlays.remove(owner);
        this.policies.remove(owner);
    }

    @Override
    public void setPassPolicy(String owner, AvelRegionPassPolicy policy) {
        this.policies.put(owner, policy);
    }

    @Override
    public void setOverlay(String owner, AvelRegionOverlay overlay) {
        if (overlay == null) this.overlays.remove(owner);
        else this.overlays.put(owner, overlay);
    }

    @Override
    public boolean beginRegion(AvelRegionView view) {
        if (this.host == null || this.callbackOwner == null) {
            throw new IllegalStateException("beginRegion is only valid inside an AvelRegionRenderer call");
        }
        if (this.host.isOpen()) throw new IllegalStateException("Regions cannot be nested");
        return this.host.begin(this.callbackOwner, view);
    }

    @Override
    public void endRegion() {
        if (this.host != null && this.host.isOpen()) this.host.end();
    }

    @Override
    public boolean isRenderingRegion() {
        return AvelWorldFrame.isRenderingRegion();
    }

    private void renderOwner(String owner, float partialTick) {
        AvelRegionRenderer renderer = this.renderers.get(owner);
        if (renderer == null) return;
        this.callbackOwner = owner;
        try {
            renderer.render(partialTick);
        } catch (RuntimeException exception) {
            Avel.LOGGER.error("Region renderer {} failed and was unregistered", owner, exception);
            unregister(owner);
        } finally {
            this.callbackOwner = null;
            if (this.host != null && this.host.isOpen()) this.host.end();
        }
    }

    private void drawOverlay(String owner, AvelRegionOverlay overlay) {
        try {
            overlay.draw();
        } catch (RuntimeException exception) {
            Avel.LOGGER.error("Region overlay {} failed and was removed", owner, exception);
            this.overlays.remove(owner);
        }
    }
}
