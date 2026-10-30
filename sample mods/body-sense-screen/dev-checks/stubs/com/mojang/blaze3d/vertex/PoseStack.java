package com.mojang.blaze3d.vertex;

public class PoseStack {
    public int depth;

    public void pushPose() {
        depth++;
    }

    public void popPose() {
        depth--;
    }

    public void translate(float x, float y, float z) {
    }

    public void scale(float x, float y, float z) {
    }
}
