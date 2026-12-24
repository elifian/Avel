package dev.elifian.avel.common.runtime.shadow;

import com.mojang.blaze3d.vertex.VertexConsumer;

public final class AvelDiscardingVertexConsumer implements VertexConsumer {
    public static final AvelDiscardingVertexConsumer INSTANCE = new AvelDiscardingVertexConsumer();

    private AvelDiscardingVertexConsumer() {
    }

//#if MC >= 1.21.1
    @Override
    public VertexConsumer addVertex(float x, float y, float z) {
        return this;
    }

    @Override
    public VertexConsumer setColor(int red, int green, int blue, int alpha) {
        return this;
    }

    @Override
    public VertexConsumer setUv(float u, float v) {
        return this;
    }

    @Override
    public VertexConsumer setUv1(int u, int v) {
        return this;
    }

    @Override
    public VertexConsumer setUv2(int u, int v) {
        return this;
    }

    @Override
    public VertexConsumer setNormal(float x, float y, float z) {
        return this;
    }
//#else
    //$$ @Override
    //$$ public VertexConsumer vertex(double x, double y, double z) {
        //$$ return this;
    //$$ }
//$$
    //$$ @Override
    //$$ public VertexConsumer color(int red, int green, int blue, int alpha) {
        //$$ return this;
    //$$ }
//$$
    //$$ @Override
    //$$ public VertexConsumer uv(float u, float v) {
        //$$ return this;
    //$$ }
//$$
    //$$ @Override
    //$$ public VertexConsumer overlayCoords(int u, int v) {
        //$$ return this;
    //$$ }
//$$
    //$$ @Override
    //$$ public VertexConsumer uv2(int u, int v) {
        //$$ return this;
    //$$ }
//$$
    //$$ @Override
    //$$ public VertexConsumer normal(float x, float y, float z) {
        //$$ return this;
    //$$ }
//$$
    //$$ @Override
    //$$ public void endVertex() {
    //$$ }
//$$
    //$$ @Override
    //$$ public void defaultColor(int red, int green, int blue, int alpha) {
    //$$ }
//$$
    //$$ @Override
    //$$ public void unsetDefaultColor() {
    //$$ }
//#endif

//#if MC >= 26.3
//$$
    //$$ @Override
    //$$ public VertexConsumer setColor(int color) {
        //$$ return this;
    //$$ }
//$$
    //$$ @Override
    //$$ public VertexConsumer setUv3(float u, float v) {
        //$$ return this;
    //$$ }
//$$
    //$$ @Override
    //$$ public VertexConsumer setLineWidth(float width) {
        //$$ return this;
    //$$ }
//#endif
}
