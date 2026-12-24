package dev.elifian.avel.common.shader.host;

/** The textures the host binds for every native pack, declared once here for the AvelSL prelude. */
public enum AvelHostTexture {
    GTEXTURE("gtexture", "sampler2D"),
    LIGHTMAP("lightmap", "sampler2D"),
    NORMALS("normals", "sampler2D"),
    SPECULAR("specular", "sampler2D"),
    NOISETEX("noisetex", "sampler2D"),
    DEPTHTEX0("depthtex0", "sampler2D"),
    DEPTHTEX1("depthtex1", "sampler2D"),
    DEPTHTEX2("depthtex2", "sampler2D"),
    SHADOWTEX0("shadowtex0", "sampler2D"),
    SHADOWTEX1("shadowtex1", "sampler2D"),
    SHADOWTEX0_HW("shadowtex0HW", "sampler2DShadow"),
    SHADOWTEX1_HW("shadowtex1HW", "sampler2DShadow"),
    MOVED_BLOCKS("movedBlocks", "sampler3D");

    private final String slName;
    private final String slType;

    AvelHostTexture(String slName, String slType) {
        this.slName = slName;
        this.slType = slType;
    }

    public String slName() {
        return this.slName;
    }

    public String slType() {
        return this.slType;
    }
}
