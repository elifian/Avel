package dev.elifian.avel.common.runtime.uniform.view;

import dev.elifian.avel.common.runtime.chunk.AvelChunkDrawTransform;
import dev.elifian.avel.common.runtime.uniform.AvelFrameLayout;
import dev.elifian.avel.common.runtime.uniform.AvelFrameWriter;
import org.joml.Matrix4fc;

public final class AvelChunkTransformUniforms {
    private static final int CHUNK_MODEL = AvelFrameLayout.offset("avelChunkModel");
    private static final int CHUNK_MOTION = AvelFrameLayout.offset("avelChunkMotion");
    private static final int CHUNK_TRANSFORMED = AvelFrameLayout.offset("avelChunkTransformed");
    private static final int NEVER_WRITTEN = -1;

    private final AvelFrameWriter frame;
    private int writtenRevision = NEVER_WRITTEN;

    public AvelChunkTransformUniforms(AvelFrameWriter frame) {
        this.frame = frame;
    }

    public void forgetWrittenValues() {
        this.writtenRevision = NEVER_WRITTEN;
    }

    public void writeMotion(Matrix4fc motion) {
        this.writtenRevision = NEVER_WRITTEN;
        this.frame.mat4At(CHUNK_MOTION, motion);
        this.frame.integerAt(CHUNK_TRANSFORMED, 1);
    }

    public void writeCurrentTransform() {
        int revision = AvelChunkDrawTransform.revision();
        if (revision == this.writtenRevision) {
            return;
        }
        this.writtenRevision = revision;
        this.frame.mat4At(CHUNK_MODEL, AvelChunkDrawTransform.cameraRelativeModel());
        this.frame.mat4At(CHUNK_MOTION, AvelChunkDrawTransform.motion());
        this.frame.integerAt(CHUNK_TRANSFORMED, AvelChunkDrawTransform.isTransformed() ? 1 : 0);
    }
}
