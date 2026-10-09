package dev.elifian.chaoslumen.common.pack.program;

public enum LumenShaderStage {
    VERTEX("vsh", "VERTEX_SHADER"),
    TESS_CONTROL("tcs", "TESS_CONTROL_SHADER"),
    TESS_EVALUATION("tes", "TESS_EVALUATION_SHADER"),
    GEOMETRY("gsh", "GEOMETRY_SHADER"),
    FRAGMENT("fsh", "FRAGMENT_SHADER"),
    COMPUTE("csh", "COMPUTE_SHADER");

    private final String extension;
    private final String define;

    LumenShaderStage(String extension, String define) {
        this.extension = extension;
        this.define = define;
    }

    public String extension() {
        return this.extension;
    }

    public String define() {
        return this.define;
    }
}
