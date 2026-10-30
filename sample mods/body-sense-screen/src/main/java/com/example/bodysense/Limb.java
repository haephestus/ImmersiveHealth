package com.example.bodysense;

/**
 * The six body regions the player can examine.
 *
 * All coordinates are in "stage space": a 220 x 360 pixel canvas with the figure facing the viewer.
 * The character's RIGHT arm and leg therefore sit on the LEFT of the screen. Keep this convention
 * everywhere (labels, text, hit testing) so "Left arm" always means the character's left arm.
 *
 * The same numbers are used in the HTML mockup, so the two can be compared side by side.
 */
public enum Limb {
    HEAD("Head", "head",
            new int[]{77, 1, 66, 52},
            new int[]{96, 36, 10, 8},
            new Bone(86, 8, 48, 36),
            new Bone(96, 22, 10, 10, true),
            new Bone(114, 22, 10, 10, true),
            new Bone(108, 34, 4, 4, true),
            new Bone(94, 44, 32, 8)),

    TORSO("Chest", "chest",
            new int[]{85, 53, 50, 134},
            new int[]{100, 100, 14, 12},
            new Bone(106, 58, 8, 104),
            new Bone(88, 66, 44, 6),
            new Bone(88, 80, 44, 6),
            new Bone(88, 94, 44, 6),
            new Bone(88, 108, 44, 6),
            new Bone(90, 164, 40, 16)),

    RIGHT_ARM("Right arm", "right arm",
            new int[]{56, 55, 28, 122},
            new int[]{64, 118, 12, 10},
            new Bone(66, 60, 16, 8),
            new Bone(66, 64, 8, 46),
            new Bone(66, 114, 8, 44),
            new Bone(62, 160, 16, 10)),

    LEFT_ARM("Left arm", "left arm",
            new int[]{136, 55, 28, 122},
            new int[]{144, 118, 12, 10},
            new Bone(138, 60, 16, 8),
            new Bone(146, 64, 8, 46),
            new Bone(146, 114, 8, 44),
            new Bone(142, 160, 16, 10)),

    RIGHT_LEG("Right leg", "right leg",
            new int[]{80, 181, 32, 166},
            new int[]{89, 242, 14, 12},
            new Bone(92, 186, 10, 70),
            new Bone(90, 256, 14, 8),
            new Bone(92, 262, 10, 66),
            new Bone(86, 330, 22, 10)),

    LEFT_LEG("Left leg", "left leg",
            new int[]{112, 181, 30, 166},
            new int[]{119, 242, 14, 12},
            new Bone(118, 186, 10, 70),
            new Bone(116, 256, 14, 8),
            new Bone(118, 262, 10, 66),
            new Bone(112, 330, 22, 10));

    /** One rectangle of the pixel skeleton. A "hole" is drawn dark (eye sockets, nose). */
    public record Bone(int x, int y, int w, int h, boolean hole) {
        public Bone(int x, int y, int w, int h) {
            this(x, y, w, h, false);
        }
    }

    private final String label;
    private final String noun;
    private final int[] hit;      // x, y, w, h
    private final int[] blotch;   // x, y, w, h  (where a wet patch is drawn)
    private final Bone[] bones;
    private final int[] bounds;   // minX, minY, maxX, maxY

    Limb(String label, String noun, int[] hit, int[] blotch, Bone... bones) {
        this.label = label;
        this.noun = noun;
        this.hit = hit;
        this.blotch = blotch;
        this.bones = bones;
        int minX = Integer.MAX_VALUE;
        int minY = Integer.MAX_VALUE;
        int maxX = Integer.MIN_VALUE;
        int maxY = Integer.MIN_VALUE;
        for (Bone b : bones) {
            minX = Math.min(minX, b.x());
            minY = Math.min(minY, b.y());
            maxX = Math.max(maxX, b.x() + b.w());
            maxY = Math.max(maxY, b.y() + b.h());
        }
        this.bounds = new int[]{minX, minY, maxX, maxY};
    }

    /** Title shown above the felt description, e.g. "Left arm". */
    public String label() {
        return label;
    }

    /** Lower-case noun for sentences, e.g. "left arm". */
    public String noun() {
        return noun;
    }

    public int[] hit() {
        return hit;
    }

    public int[] blotch() {
        return blotch;
    }

    public Bone[] bones() {
        return bones;
    }

    public int[] bounds() {
        return bounds;
    }

    public boolean isArm() {
        return this == LEFT_ARM || this == RIGHT_ARM;
    }

    public boolean isLeg() {
        return this == LEFT_LEG || this == RIGHT_LEG;
    }

    /** True when a point in stage space falls inside this limb's click area. */
    public boolean hitContains(float sx, float sy) {
        return sx >= hit[0] && sx < hit[0] + hit[2] && sy >= hit[1] && sy < hit[1] + hit[3];
    }
}
