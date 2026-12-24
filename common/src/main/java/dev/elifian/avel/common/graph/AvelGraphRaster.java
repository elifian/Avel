package dev.elifian.avel.common.graph;

import java.util.Map;

/**
 * Fixed-function state of a draw node. Scene draws always take culling from the host batch; {@link #SCENE} also
 * keeps its blend and depth state.
 *
 * @param blend blend of every color attachment without an entry in blendByResource
 * @param blendByResource blend per color attachment, keyed by resource id; HOST only under a HOST blend
 */
public record AvelGraphRaster(AvelGraphBlend blend, Map<String, AvelGraphBlend> blendByResource, AvelGraphDepthTest depthTest) {
    public static final AvelGraphRaster SCREEN = new AvelGraphRaster(AvelGraphBlend.OFF, Map.of(), AvelGraphDepthTest.OFF);
    public static final AvelGraphRaster SCENE = new AvelGraphRaster(AvelGraphBlend.HOST, Map.of(), AvelGraphDepthTest.HOST);

    public AvelGraphRaster {
        blendByResource = Map.copyOf(blendByResource);
        if (!blend.isHost() && blendByResource.containsValue(AvelGraphBlend.HOST)) throw new IllegalArgumentException("Host blend per attachment under a node blend: " + blendByResource);
    }

    public AvelGraphBlend blendFor(String resource) {
        return this.blendByResource.getOrDefault(resource, this.blend);
    }

    public AvelGraphRaster withBlend(AvelGraphBlend blend) {
        return new AvelGraphRaster(blend, this.blendByResource, this.depthTest);
    }

    public AvelGraphRaster withDepthTest(AvelGraphDepthTest depthTest) {
        return new AvelGraphRaster(this.blend, this.blendByResource, depthTest);
    }
}
