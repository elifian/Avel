package dev.elifian.chaoslumen.common.pack.program;

public record LumenDimension(String folder) {
    public static final LumenDimension OVERWORLD = new LumenDimension("world0");
    public static final LumenDimension NETHER = new LumenDimension("world-1");
    public static final LumenDimension END = new LumenDimension("world1");
    public static final LumenDimension ROOT = new LumenDimension("");
    private static final String SHADERS_FOLDER = "shaders/";

    public static LumenDimension vanilla(String dimensionId) {
        return switch (dimensionId) {
            case "minecraft:overworld" -> OVERWORLD;
            case "minecraft:the_nether" -> NETHER;
            case "minecraft:the_end" -> END;
            default -> null;
        };
    }

    public String path(String file) {
        if (this.folder.isEmpty()) {
            return SHADERS_FOLDER + file;
        }
        return SHADERS_FOLDER + this.folder + "/" + file;
    }
}
