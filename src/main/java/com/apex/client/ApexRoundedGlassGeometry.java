package com.apex.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.rendertype.RenderType;

/**
 * A rounded, translucent surface fitted to the animated vanilla player model.
 *
 * The surface is submitted in each source ModelPart's own pose, so it follows head look,
 * arm swings, walking, sneaking, and the player's slim/wide skin model. Each cuboid face
 * is tessellated into a small grid and projected onto a rounded-box profile instead of
 * using another enlarged, square armor shell.
 */
final class ApexRoundedGlassGeometry {
    private static final int FACE_SEGMENTS = 6;
    private static final float EDGE_RADIUS = 0.82f;
    private static final int VERTEX_ALPHA = 148;

    private ApexRoundedGlassGeometry() {
        throw new UnsupportedOperationException("Utility class");
    }

    static void submit(PlayerModel model, PoseStack poseStack, SubmitNodeCollector collector,
                       RenderType renderType, int packedLight, boolean slim) {
        RenderType glowType = ApexAuraPipelines.available()
                ? ApexAuraPipelines.additiveQuads() : null;

        // Core skin geometry.
        submitPart(model.head, poseStack, collector, renderType, glowType, packedLight,
                -4.0f, -8.0f, -4.0f, 4.0f, 0.0f, 4.0f, EDGE_RADIUS);
        submitPart(model.body, poseStack, collector, renderType, glowType, packedLight,
                -4.0f, 0.0f, -2.0f, 4.0f, 12.0f, 2.0f, EDGE_RADIUS * 0.82f);

        float rightMinX = slim ? -2.0f : -3.0f;
        float rightMaxX = slim ? 1.0f : 1.0f;
        float leftMinX = -1.0f;
        float leftMaxX = slim ? 2.0f : 3.0f;

        submitPart(model.rightArm, poseStack, collector, renderType, glowType, packedLight,
                rightMinX, -2.0f, -2.0f, rightMaxX, 10.0f, 2.0f, EDGE_RADIUS * 0.52f);
        submitPart(model.leftArm, poseStack, collector, renderType, glowType, packedLight,
                leftMinX, -2.0f, -2.0f, leftMaxX, 10.0f, 2.0f, EDGE_RADIUS * 0.52f);
        submitPart(model.rightLeg, poseStack, collector, renderType, glowType, packedLight,
                -2.0f, 0.0f, -2.0f, 2.0f, 12.0f, 2.0f, EDGE_RADIUS * 0.56f);
        submitPart(model.leftLeg, poseStack, collector, renderType, glowType, packedLight,
                -2.0f, 0.0f, -2.0f, 2.0f, 12.0f, 2.0f, EDGE_RADIUS * 0.56f);

        // Skin overlays are separate animated parts; they receive their own softly beveled glass layer.
        submitNested(model.head, model.hat, poseStack, collector, renderType, glowType, packedLight,
                -4.5f, -8.5f, -4.5f, 4.5f, 0.5f, 4.5f, EDGE_RADIUS * 0.76f);
        submitNested(model.body, model.jacket, poseStack, collector, renderType, glowType, packedLight,
                -4.25f, 0.25f, -2.25f, 4.25f, 12.25f, 2.25f, EDGE_RADIUS * 0.74f);

        submitNested(model.rightArm, model.rightSleeve, poseStack, collector, renderType, glowType, packedLight,
                rightMinX - 0.25f, -2.25f, -2.25f, rightMaxX + 0.25f, 10.25f, 2.25f, EDGE_RADIUS * 0.50f);
        submitNested(model.leftArm, model.leftSleeve, poseStack, collector, renderType, glowType, packedLight,
                leftMinX - 0.25f, -2.25f, -2.25f, leftMaxX + 0.25f, 10.25f, 2.25f, EDGE_RADIUS * 0.50f);
        submitNested(model.rightLeg, model.rightPants, poseStack, collector, renderType, glowType, packedLight,
                -2.25f, -0.25f, -2.25f, 2.25f, 12.25f, 2.25f, EDGE_RADIUS * 0.52f);
        submitNested(model.leftLeg, model.leftPants, poseStack, collector, renderType, glowType, packedLight,
                -2.25f, -0.25f, -2.25f, 2.25f, 12.25f, 2.25f, EDGE_RADIUS * 0.52f);
    }

    private static void submitPart(ModelPart part, PoseStack poseStack, SubmitNodeCollector collector,
                                   RenderType renderType, RenderType glowType, int packedLight,
                                   float minX, float minY, float minZ,
                                   float maxX, float maxY, float maxZ, float radius) {
        if (part == null || !part.visible || part.skipDraw) return;
        poseStack.pushPose();
        part.translateAndRotate(poseStack);
        collector.submitCustomGeometry(poseStack, renderType,
                (pose, buffer) -> drawRoundedBox(pose, buffer, packedLight,
                        minX, minY, minZ, maxX, maxY, maxZ, radius, false));
        if (glowType != null) {
            collector.submitCustomGeometry(poseStack, glowType,
                    (pose, buffer) -> drawRoundedBox(pose, buffer, packedLight,
                            minX, minY, minZ, maxX, maxY, maxZ, radius, true));
        }
        poseStack.popPose();
    }

    private static void submitNested(ModelPart parent, ModelPart child,
                                     PoseStack poseStack, SubmitNodeCollector collector,
                                     RenderType renderType, RenderType glowType, int packedLight,
                                     float minX, float minY, float minZ,
                                     float maxX, float maxY, float maxZ, float radius) {
        if (parent == null || child == null || !parent.visible || !child.visible || child.skipDraw) return;
        poseStack.pushPose();
        parent.translateAndRotate(poseStack);
        child.translateAndRotate(poseStack);
        collector.submitCustomGeometry(poseStack, renderType,
                (pose, buffer) -> drawRoundedBox(pose, buffer, packedLight,
                        minX, minY, minZ, maxX, maxY, maxZ, radius, false));
        if (glowType != null) {
            collector.submitCustomGeometry(poseStack, glowType,
                    (pose, buffer) -> drawRoundedBox(pose, buffer, packedLight,
                            minX, minY, minZ, maxX, maxY, maxZ, radius, true));
        }
        poseStack.popPose();
    }

    private static void drawRoundedBox(PoseStack.Pose pose, VertexConsumer buffer, int packedLight,
                                       float minX, float minY, float minZ,
                                       float maxX, float maxY, float maxZ, float radius,
                                       boolean glowPass) {
        float hx = (maxX - minX) * 0.5f;
        float hy = (maxY - minY) * 0.5f;
        float hz = (maxZ - minZ) * 0.5f;
        float cx = (maxX + minX) * 0.5f;
        float cy = (maxY + minY) * 0.5f;
        float cz = (maxZ + minZ) * 0.5f;
        float r = Math.min(radius, Math.min(hx, Math.min(hy, hz)) * 0.78f);

        float[] p00 = new float[6];
        float[] p10 = new float[6];
        float[] p11 = new float[6];
        float[] p01 = new float[6];

        for (int axis = 0; axis < 3; axis++) {
            for (int side = -1; side <= 1; side += 2) {
                for (int u = 0; u < FACE_SEGMENTS; u++) {
                    float u0 = -1.0f + 2.0f * u / FACE_SEGMENTS;
                    float u1 = -1.0f + 2.0f * (u + 1) / FACE_SEGMENTS;
                    for (int v = 0; v < FACE_SEGMENTS; v++) {
                        float v0 = -1.0f + 2.0f * v / FACE_SEGMENTS;
                        float v1 = -1.0f + 2.0f * (v + 1) / FACE_SEGMENTS;

                        setRawPoint(axis, side, u0, v0, hx, hy, hz, cx, cy, cz, p00);
                        setRawPoint(axis, side, u1, v0, hx, hy, hz, cx, cy, cz, p10);
                        setRawPoint(axis, side, u1, v1, hx, hy, hz, cx, cy, cz, p11);
                        setRawPoint(axis, side, u0, v1, hx, hy, hz, cx, cy, cz, p01);

                        roundPoint(p00, hx, hy, hz, cx, cy, cz, r, axis, side);
                        roundPoint(p10, hx, hy, hz, cx, cy, cz, r, axis, side);
                        roundPoint(p11, hx, hy, hz, cx, cy, cz, r, axis, side);
                        roundPoint(p01, hx, hy, hz, cx, cy, cz, r, axis, side);

                        float u00 = textureU(axis, p00, hx, hy, hz, cx, cy, cz);
                        float v00 = textureV(axis, p00, hx, hy, hz, cx, cy, cz);
                        float u10 = textureU(axis, p10, hx, hy, hz, cx, cy, cz);
                        float v10 = textureV(axis, p10, hx, hy, hz, cx, cy, cz);
                        float u11 = textureU(axis, p11, hx, hy, hz, cx, cy, cz);
                        float v11 = textureV(axis, p11, hx, hy, hz, cx, cy, cz);
                        float u01 = textureU(axis, p01, hx, hy, hz, cx, cy, cz);
                        float v01 = textureV(axis, p01, hx, hy, hz, cx, cy, cz);

                        if (glowPass && !(isBevel(p00) || isBevel(p10)
                                || isBevel(p11) || isBevel(p01))) {
                            continue;
                        }

                        boolean reverse = (axis == 0 && side > 0)
                                || (axis == 1 && side > 0)
                                || (axis == 2 && side < 0);
                        if (glowPass) {
                            if (reverse) {
                                putGlowVertex(buffer, pose, p00);
                                putGlowVertex(buffer, pose, p01);
                                putGlowVertex(buffer, pose, p11);
                                putGlowVertex(buffer, pose, p10);
                            } else {
                                putGlowVertex(buffer, pose, p00);
                                putGlowVertex(buffer, pose, p10);
                                putGlowVertex(buffer, pose, p11);
                                putGlowVertex(buffer, pose, p01);
                            }
                        } else if (reverse) {
                            putVertex(buffer, pose, p00, u00, v00, packedLight);
                            putVertex(buffer, pose, p01, u01, v01, packedLight);
                            putVertex(buffer, pose, p11, u11, v11, packedLight);
                            putVertex(buffer, pose, p10, u10, v10, packedLight);
                        } else {
                            putVertex(buffer, pose, p00, u00, v00, packedLight);
                            putVertex(buffer, pose, p10, u10, v10, packedLight);
                            putVertex(buffer, pose, p11, u11, v11, packedLight);
                            putVertex(buffer, pose, p01, u01, v01, packedLight);
                        }
                    }
                }
            }
        }
    }

    // out[] stores local x/y/z in blocks, followed by the rounded-surface normal.
    private static void setRawPoint(int axis, int side, float u, float v,
                                    float hx, float hy, float hz,
                                    float cx, float cy, float cz, float[] out) {
        if (axis == 0) {
            out[0] = cx + side * hx;
            out[1] = cy + v * hy;
            out[2] = cz + u * hz;
        } else if (axis == 1) {
            out[0] = cx + u * hx;
            out[1] = cy + side * hy;
            out[2] = cz + v * hz;
        } else {
            out[0] = cx + u * hx;
            out[1] = cy + v * hy;
            out[2] = cz + side * hz;
        }
    }

    private static void roundPoint(float[] p, float hx, float hy, float hz,
                                   float cx, float cy, float cz,
                                   float radius, int axis, int side) {
        float localX = p[0] - cx;
        float localY = p[1] - cy;
        float localZ = p[2] - cz;
        float qx = clamp(localX, -hx + radius, hx - radius);
        float qy = clamp(localY, -hy + radius, hy - radius);
        float qz = clamp(localZ, -hz + radius, hz - radius);
        float dx = localX - qx;
        float dy = localY - qy;
        float dz = localZ - qz;
        float length = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (length > 1.0e-5f) {
            float inv = 1.0f / length;
            p[0] = (cx + qx + dx * radius * inv) / 16.0f;
            p[1] = (cy + qy + dy * radius * inv) / 16.0f;
            p[2] = (cz + qz + dz * radius * inv) / 16.0f;
            p[3] = dx * inv;
            p[4] = dy * inv;
            p[5] = dz * inv;
        } else {
            p[0] = (cx + localX) / 16.0f;
            p[1] = (cy + localY) / 16.0f;
            p[2] = (cz + localZ) / 16.0f;
            p[3] = axis == 0 ? side : 0.0f;
            p[4] = axis == 1 ? side : 0.0f;
            p[5] = axis == 2 ? side : 0.0f;
        }
    }

    private static float textureU(int axis, float[] p, float hx, float hy, float hz,
                                  float cx, float cy, float cz) {
        return axis == 0 ? clamp01(((p[2] * 16.0f - cz) / hz + 1.0f) * 0.5f)
                : clamp01(((p[0] * 16.0f - cx) / hx + 1.0f) * 0.5f);
    }

    private static float textureV(int axis, float[] p, float hx, float hy, float hz,
                                  float cx, float cy, float cz) {
        return axis == 0 ? clamp01(((p[1] * 16.0f - cy) / hy + 1.0f) * 0.5f)
                : axis == 1 ? clamp01(((p[2] * 16.0f - cz) / hz + 1.0f) * 0.5f)
                : clamp01(((p[1] * 16.0f - cy) / hy + 1.0f) * 0.5f);
    }

    private static boolean isBevel(float[] p) {
        int axes = 0;
        if (Math.abs(p[3]) > 0.16f) axes++;
        if (Math.abs(p[4]) > 0.16f) axes++;
        if (Math.abs(p[5]) > 0.16f) axes++;
        return axes >= 2;
    }

    private static void putGlowVertex(VertexConsumer buffer, PoseStack.Pose pose, float[] p) {
        float ax = Math.abs(p[3]);
        float ay = Math.abs(p[4]);
        float az = Math.abs(p[5]);
        float strongest = Math.max(ax, Math.max(ay, az));
        float secondary = ax + ay + az - strongest;
        int alpha = Math.round(36.0f + Math.min(1.0f, secondary * 1.8f) * 88.0f);
        buffer.addVertex(pose, p[0], p[1], p[2])
                .setColor(126, 224, 255, alpha);
    }

    private static void putVertex(VertexConsumer buffer, PoseStack.Pose pose, float[] p,
                                  float u, float v, int packedLight) {
        buffer.addVertex(pose, p[0], p[1], p[2])
                .setColor(255, 255, 255, VERTEX_ALPHA)
                .setUv(u, v)
                .setOverlay(OverlayTexture.NO_OVERLAY)
                .setLight(packedLight)
                .setNormal(pose, p[3], p[4], p[5]);
    }

    private static float clamp(float value, float min, float max) {
        return Math.max(min, Math.min(max, value));
    }

    private static float clamp01(float value) {
        return clamp(value, 0.0f, 1.0f);
    }
}
