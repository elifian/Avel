package dev.elifian.chaoslumen.common.pack.program;

import java.util.Locale;

public enum LumenProgramKind {
    SETUP(Group.SETUP, null),
    BEGIN(Group.BEGIN, null),
    SHADOW(Group.SHADOW, null),
    SHADOW_SOLID(Group.SHADOW, SHADOW),
    SHADOW_CUTOUT(Group.SHADOW, SHADOW),
    SHADOW_WATER(Group.SHADOW, SHADOW),
    SHADOW_ENTITIES(Group.SHADOW, SHADOW),
    SHADOW_LIGHTNING(Group.SHADOW, SHADOW_ENTITIES),
    SHADOW_BLOCK(Group.SHADOW, SHADOW),
    GBUFFERS_BASIC(Group.GBUFFERS, null),
    GBUFFERS_LINE(Group.GBUFFERS, GBUFFERS_BASIC),
    GBUFFERS_TEXTURED(Group.GBUFFERS, GBUFFERS_BASIC),
    GBUFFERS_TEXTURED_LIT(Group.GBUFFERS, GBUFFERS_TEXTURED),
    GBUFFERS_SKYBASIC(Group.GBUFFERS, GBUFFERS_BASIC),
    GBUFFERS_SKYTEXTURED(Group.GBUFFERS, GBUFFERS_TEXTURED),
    GBUFFERS_CLOUDS(Group.GBUFFERS, GBUFFERS_TEXTURED),
    GBUFFERS_TERRAIN(Group.GBUFFERS, GBUFFERS_TEXTURED_LIT),
    GBUFFERS_TERRAIN_SOLID(Group.GBUFFERS, GBUFFERS_TERRAIN),
    GBUFFERS_TERRAIN_CUTOUT_MIP(Group.GBUFFERS, GBUFFERS_TERRAIN),
    GBUFFERS_TERRAIN_CUTOUT(Group.GBUFFERS, GBUFFERS_TERRAIN),
    GBUFFERS_DAMAGEDBLOCK(Group.GBUFFERS, GBUFFERS_TERRAIN),
    GBUFFERS_BLOCK(Group.GBUFFERS, GBUFFERS_TERRAIN),
    GBUFFERS_BLOCK_TRANSLUCENT(Group.GBUFFERS, GBUFFERS_BLOCK),
    GBUFFERS_BEACONBEAM(Group.GBUFFERS, GBUFFERS_TEXTURED),
    GBUFFERS_ITEM(Group.GBUFFERS, GBUFFERS_TEXTURED_LIT),
    GBUFFERS_ENTITIES(Group.GBUFFERS, GBUFFERS_TEXTURED_LIT),
    GBUFFERS_ENTITIES_TRANSLUCENT(Group.GBUFFERS, GBUFFERS_ENTITIES),
    GBUFFERS_LIGHTNING(Group.GBUFFERS, GBUFFERS_ENTITIES),
    GBUFFERS_ENTITIES_GLOWING(Group.GBUFFERS, GBUFFERS_ENTITIES),
    GBUFFERS_PARTICLES(Group.GBUFFERS, GBUFFERS_TEXTURED_LIT),
    GBUFFERS_PARTICLES_TRANSLUCENT(Group.GBUFFERS, GBUFFERS_PARTICLES),
    GBUFFERS_ARMOR_GLINT(Group.GBUFFERS, GBUFFERS_TEXTURED),
    GBUFFERS_SPIDEREYES(Group.GBUFFERS, GBUFFERS_TEXTURED),
    GBUFFERS_HAND(Group.GBUFFERS, GBUFFERS_TEXTURED_LIT),
    GBUFFERS_WEATHER(Group.GBUFFERS, GBUFFERS_TEXTURED_LIT),
    GBUFFERS_WATER(Group.GBUFFERS, GBUFFERS_TERRAIN),
    DH_TERRAIN(Group.GBUFFERS, GBUFFERS_TERRAIN),
    DH_WATER(Group.GBUFFERS, GBUFFERS_WATER),
    DH_SHADOW(Group.SHADOW, SHADOW),
    GBUFFERS_HAND_WATER(Group.GBUFFERS, GBUFFERS_HAND),
    SHADOWCOMP(Group.SHADOWCOMP, null),
    PREPARE(Group.PREPARE, null),
    DEFERRED(Group.DEFERRED, null),
    COMPOSITE(Group.COMPOSITE, null),
    FINAL(Group.FINAL, null);

    public enum Group {
        SETUP,
        BEGIN,
        SHADOW,
        GBUFFERS,
        SHADOWCOMP,
        PREPARE,
        DEFERRED,
        COMPOSITE,
        FINAL;

        public boolean isNumbered() {
            return this == SETUP || this == BEGIN || this == SHADOWCOMP || this == PREPARE || this == DEFERRED
                    || this == COMPOSITE;
        }

        public boolean isFullscreen() {
            return this == BEGIN || this == PREPARE || this == DEFERRED || this == COMPOSITE || this == FINAL;
        }

        public boolean isComputeOnly() {
            return this == SETUP;
        }
    }

    private final Group group;
    private final LumenProgramKind fallback;
    private final String fileName;

    LumenProgramKind(Group group, LumenProgramKind fallback) {
        this.group = group;
        this.fallback = fallback;
        this.fileName = name().toLowerCase(Locale.ROOT);
    }

    public static LumenProgramKind byFileName(String fileName) {
        for (LumenProgramKind kind : values()) {
            if (kind.fileName.equals(fileName)) {
                return kind;
            }
        }
        return null;
    }

    public Group group() {
        return this.group;
    }

    public LumenProgramKind fallback() {
        return this.fallback;
    }

    public String fileName() {
        return this.fileName;
    }

    public boolean isShadow() {
        return this.group == Group.SHADOW;
    }

    public boolean isGbuffers() {
        return this.group == Group.GBUFFERS;
    }

    public boolean drawsSky() {
        return this == GBUFFERS_SKYBASIC || this == GBUFFERS_SKYTEXTURED || this == GBUFFERS_CLOUDS;
    }
}
