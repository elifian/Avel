package dev.elifian.avel.common.world.render;

import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.Item;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;

/**
 * Pose history of the first-person hand leaves, a leaf being one model drawn under one pose: a held item, an arm or a
 * map. The motion of a leaf takes a view position of this frame to the previous frame's through both frames' poses and
 * hand projections; it is the zero matrix when the leaf has no previous pose or its model changed since. Animations
 * inside a leaf's model (a drawn bow, a charging trident) are not part of its pose.
 */
public final class AvelHandMotion {
    static final Matrix4fc UNKNOWN = new Matrix4f().zero();
    /** A two-handed map draws the most leaves under one arm: both arms and the map. */
    private static final int LEAVES_PER_HAND = 3;
    static final int LEAVES = InteractionHand.values().length * LEAVES_PER_HAND;

    private final Matrix4f[] currentPoses = matrices();
    private final Matrix4f[] previousPoses = matrices();
    private final Matrix4f[] motions = matrices();
    private final Item[] currentItems = new Item[LEAVES];
    private final Item[] previousItems = new Item[LEAVES];
    private final Leaf[] currentLeaves = new Leaf[LEAVES];
    private final Leaf[] previousLeaves = new Leaf[LEAVES];
    private final boolean[] hasCurrent = new boolean[LEAVES];
    private final boolean[] hasPrevious = new boolean[LEAVES];
    private final Matrix4f currentProjection = new Matrix4f();
    private final Matrix4f previousProjection = new Matrix4f();
    private final Matrix4f inversePose = new Matrix4f();
    private boolean hasCurrentProjection;
    private boolean hasPreviousProjection;
    private Item armItem;
    private int nextLeaf;
    private int handEnd;

    private static Matrix4f[] matrices() {
        Matrix4f[] matrices = new Matrix4f[LEAVES];
        for (int i = 0; i < LEAVES; i++) matrices[i] = new Matrix4f();
        return matrices;
    }

    /** Makes the poses captured since the last call the previous frame's; the hands draw once or twice per frame. */
    void beginFrame() {
        for (int i = 0; i < LEAVES; i++) {
            this.hasPrevious[i] = this.hasCurrent[i];
            this.hasCurrent[i] = false;
            this.previousPoses[i].set(this.currentPoses[i]);
            this.previousItems[i] = this.currentItems[i];
            this.previousLeaves[i] = this.currentLeaves[i];
        }
        this.hasPreviousProjection = this.hasCurrentProjection;
        this.hasCurrentProjection = false;
        this.previousProjection.set(this.currentProjection);
    }

    /** Takes the unjittered hand projection of this frame. */
    void setProjection(Matrix4fc projection) {
        this.currentProjection.set(projection);
        this.hasCurrentProjection = true;
    }

    void beginArm(InteractionHand hand, Item item) {
        this.armItem = item;
        this.nextLeaf = hand.ordinal() * LEAVES_PER_HAND;
        this.handEnd = this.nextLeaf + LEAVES_PER_HAND;
    }

    /**
     * Records the next leaf of the current arm drawn under {@code modelView * pose} and returns its slot, or -1 when the
     * arm draws more leaves than vanilla does.
     */
    int beginLeaf(Matrix4fc modelView, Matrix4fc pose, Leaf leaf) {
        if (this.nextLeaf >= this.handEnd) return -1;
        int slot = this.nextLeaf++;
        Matrix4f current = this.currentPoses[slot].set(modelView).mul(pose);
        this.currentItems[slot] = this.armItem;
        this.currentLeaves[slot] = leaf;
        this.hasCurrent[slot] = true;
        Matrix4f motion = this.motions[slot];
        Matrix4f previous = this.previousPoses[slot];
        if (!this.hasPrevious[slot] || !this.hasPreviousProjection || this.previousItems[slot] != this.armItem || this.previousLeaves[slot] != leaf) {
            motion.zero();
        } else if (previous.equals(current) && this.previousProjection.equals(this.currentProjection)) {
            motion.identity();
        } else {
            motion.set(this.currentProjection).invert().mul(this.previousProjection).mul(previous).mul(this.inversePose.set(current).invert());
        }
        return slot;
    }

    Matrix4fc motion(int slot) {
        return slot < 0 ? UNKNOWN : this.motions[slot];
    }

    /** What a leaf draws; with the arm's held item it tells whether the leaf still shows the model it showed last frame. */
    public enum Leaf {
        ITEM,
        ARM,
        MAP_ARM,
        MAP
    }
}
