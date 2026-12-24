package dev.elifian.avel.common.graph;

/**
 * Typed pack parameter. A non-live parameter is fixed while compiling: conditions on it fold and shaders specialize
 * it as a constant. A live parameter stays a uniform that edits may blend every frame without a rebuild.
 */
public record AvelGraphParameter(String id, Type type, double minimum, double maximum, double defaultValue, double value, boolean isLive) {
    public enum Type {
        BOOL, INT, FLOAT
    }

    public static AvelGraphParameter of(String id, Type type, double minimum, double maximum, double defaultValue, boolean isLive) {
        return new AvelGraphParameter(id, type, minimum, maximum, defaultValue, defaultValue, isLive);
    }

    public static AvelGraphParameter toggle(String id, boolean defaultValue, boolean isLive) {
        double value = defaultValue ? 1.0 : 0.0;
        return new AvelGraphParameter(id, Type.BOOL, 0.0, 1.0, value, value, isLive);
    }

    public AvelGraphParameter withValue(double value) {
        return new AvelGraphParameter(this.id, this.type, this.minimum, this.maximum, this.defaultValue, value, this.isLive);
    }

    /** Explains why value can't be held by this parameter, or returns null when it can. */
    public String rejects(double value) {
        if (Double.isNaN(value) || value < this.minimum || value > this.maximum) return "value " + value + " is outside " + this.minimum + ".." + this.maximum;
        if (this.type != Type.FLOAT && value != Math.rint(value)) return "value " + value + " is not whole";
        return null;
    }
}
