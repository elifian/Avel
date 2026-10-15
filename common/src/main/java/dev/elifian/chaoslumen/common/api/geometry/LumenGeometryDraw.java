package dev.elifian.chaoslumen.common.api.geometry;

import dev.elifian.chaoslib.common.api.ChaosApi;
import org.joml.Matrix4fc;

/**
 * A bound pack program; the caller binds its own vertex array and issues GL draws until {@link #close()}.
 * Uniform locations refer to names from {@link LumenVertexFormat#declarations()}; -1 means the name is unused.
 * Every setter first rebinds the pack program if the caller's GL calls replaced it.
 */
@ChaosApi.Since("0.1.0")
public interface LumenGeometryDraw extends AutoCloseable {
    void setMatrices(Matrix4fc modelView, Matrix4fc projection);

    int uniform(String name);

    void uniform1f(int location, float value);

    void uniform3f(int location, float x, float y, float z);

    void uniform4f(int location, float x, float y, float z, float w);

    void uniform1i(int location, int value);

    void uniformMatrix4(int location, Matrix4fc matrix);

    @Override
    void close();
}
