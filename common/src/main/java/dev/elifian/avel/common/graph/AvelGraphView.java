package dev.elifian.avel.common.graph;

/** Camera a scene draw renders from. A pipeline has at most one camera view, the host's main view. */
public sealed interface AvelGraphView permits AvelGraphView.Camera, AvelGraphView.Shadow, AvelGraphView.Custom {
    String id();

    /** Main view; its geometry is issued by the host in the fixed segment order of {@link AvelGraphAnchor}. */
    record Camera(String id) implements AvelGraphView {
    }

    /** Sun shadow view split into cascades; scene draws into it with several cascades attach array textures. */
    record Shadow(String id, int cascades) implements AvelGraphView {
    }

    /** Extra view provided by the host or a mod under source, such as a region window or a reflection camera. */
    record Custom(String id, String source) implements AvelGraphView {
    }
}
