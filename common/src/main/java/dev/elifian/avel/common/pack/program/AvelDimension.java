package dev.elifian.avel.common.pack.program;

public record AvelDimension(String folder) {
    public static final AvelDimension OVERWORLD = new AvelDimension("world0");
    public static final AvelDimension NETHER = new AvelDimension("world-1");
    public static final AvelDimension END = new AvelDimension("world1");
    public static final AvelDimension ROOT = new AvelDimension("");
    private static final String SHADERS_FOLDER = "shaders/";

    public static AvelDimension vanilla(String dimensionId) {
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
