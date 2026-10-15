package dev.elifian.chaoslumen.common.runtime.uniform.view;

import dev.elifian.chaoslumen.common.runtime.chunk.LumenChunkDrawTransform;
import dev.elifian.chaoslumen.common.runtime.uniform.LumenFrameLayout;
import dev.elifian.chaoslumen.common.runtime.uniform.LumenFrameWriter;
import org.joml.Matrix4fc;

public final class LumenChunkTransformUniforms {
    private static final int CHUNK_MODEL = LumenFrameLayout.offset("lumenChunkModel");
    private static final int CHUNK_MOTION = LumenFrameLayout.offset("lumenChunkMotion");
    private static final int CHUNK_TRANSFORMED = LumenFrameLayout.offset("lumenChunkTransformed");
    private static final int NEVER_WRITTEN = -1;

    private final LumenFrameWriter frame;
    private int writtenRevision = NEVER_WRITTEN;

    public LumenChunkTransformUniforms(LumenFrameWriter frame) {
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
        int revision = LumenChunkDrawTransform.revision();
        if (revision == this.writtenRevision) {
            return;
        }
        this.writtenRevision = revision;
        this.frame.mat4At(CHUNK_MODEL, LumenChunkDrawTransform.cameraRelativeModel());
        this.frame.mat4At(CHUNK_MOTION, LumenChunkDrawTransform.motion());
        this.frame.integerAt(CHUNK_TRANSFORMED, LumenChunkDrawTransform.isTransformed() ? 1 : 0);
    }
}
