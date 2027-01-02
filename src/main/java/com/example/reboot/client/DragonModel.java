package com.example.reboot.client;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import java.io.Reader;
import java.util.*;

// Гладкая сетка из assets/reboot/dragon/mesh.json
public class DragonModel {
    private static final String[] TEXTURES = {"hide", "bone", "wing", "ice", "eye"};

    private static final class Bone {
        String name; float x, y, z;
        final List<List<float[]>> quads = new ArrayList<>(); // по текстурам: 4 вершины (x y z u v)
        final List<Bone> children = new ArrayList<>();
    }

    private static Bone root;

    private static void load() {
        Map<String, Bone> byName = new HashMap<>();
        try (Reader reader = Minecraft.getInstance().getResourceManager()
                .openAsReader(ResourceLocation.fromNamespaceAndPath("reboot", "dragon/mesh.json"))) {
            for (JsonElement element : JsonParser.parseReader(reader).getAsJsonObject().getAsJsonArray("bones")) {
                JsonObject o = element.getAsJsonObject();
                Bone bone = new Bone();
                bone.name = o.get("n").getAsString();
                JsonArray pivot = o.getAsJsonArray("o");
                bone.x = pivot.get(0).getAsFloat(); bone.y = pivot.get(1).getAsFloat(); bone.z = pivot.get(2).getAsFloat();
                for (int i = 0; i < TEXTURES.length; i++) bone.quads.add(new ArrayList<>());
                for (JsonElement q : o.getAsJsonArray("q")) {
                    JsonArray a = q.getAsJsonArray();
                    float[] v = new float[20];
                    for (int i = 0; i < 20; i++) v[i] = a.get(i + 1).getAsFloat();
                    bone.quads.get(a.get(0).getAsInt()).add(v);
                }
                byName.put(bone.name, bone);
                if (o.get("p").isJsonNull()) root = bone;
                else byName.get(o.get("p").getAsString()).children.add(bone);
            }
        } catch (Exception e) {
            throw new IllegalStateException("dragon mesh", e);
        }
    }

    // age — время, fly — 0..1 полёт, walk/speed — ходьба, attack и breath — 0..1, land — 0..1
    record Pose(float age, float fly, float walk, float speed, float attack, float breath, float land) {
        float[] angles(String bone) {
            float x = 0, y = 0, z = 0;
            float side = bone.contains("R") ? -1 : 1;
            float idle = (float) Math.sin(age * 0.08), flap = (float) Math.sin(age * 0.24);
            switch (bone) {
                case "neck" -> x = idle * 4 - land * 20 - breath * 12 - attack * 30;
                case "head" -> x = idle * 3 + breath * 8;
                case "jaw" -> x = -breath * 32 - attack * 20;
                case "wingL", "wingR" -> z = side * (fly * flap * 24 + (1 - fly) * (idle * 3 - 6) + land * 20);
                case "wingL2", "wingR2" -> z = side * (fly * (float) Math.sin(age * 0.24 - 1) * 18 - (1 - fly) * 28);
                default -> {
                    if (bone.startsWith("tail")) y = (float) Math.sin(age * 0.11 - bone.charAt(4) * 0.8) * 8;
                }
            }
            return new float[]{x, y, z};
        }
    }

    static void render(PoseStack stack, MultiBufferSource buffers, int light, Pose pose) {
        if (root == null) load();
        stack.pushPose();
        // без ног: парит и слегка покачивается
        stack.translate(0, 1.5f + 0.35f - 0.08f * (float) Math.sin(pose.age() * 0.1), 0);
        stack.scale(1 / 16f, -1 / 16f, 1 / 16f); // сетка задана в пикселях, ось Y вверх
        draw(root, stack, buffers, light, pose);
        stack.popPose();
    }

    private static void draw(Bone bone, PoseStack stack, MultiBufferSource buffers, int light, Pose pose) {
        stack.pushPose();
        float[] a = pose.angles(bone.name);
        stack.translate(bone.x, bone.y, bone.z);
        stack.mulPose(Axis.ZP.rotationDegrees(a[2]));
        stack.mulPose(Axis.YP.rotationDegrees(a[1]));
        stack.mulPose(Axis.XP.rotationDegrees(a[0]));
        stack.translate(-bone.x, -bone.y, -bone.z);
        PoseStack.Pose matrix = stack.last();
        for (int t = 0; t < TEXTURES.length; t++) {
            if (bone.quads.get(t).isEmpty()) continue;
            VertexConsumer out = buffers.getBuffer(RenderType.entityCutoutNoCull(
                    ResourceLocation.fromNamespaceAndPath("reboot", "textures/entity/dragon/" + TEXTURES[t] + ".png")));
            int glow = t == 4 ? 0xF000F0 : light; // глаза светятся
            for (float[] q : bone.quads.get(t)) {
                // нормаль грани по диагоналям, чтобы освещение давало объём
                org.joml.Vector3f n = new org.joml.Vector3f(q[10] - q[0], q[11] - q[1], q[12] - q[2])
                        .cross(q[15] - q[5], q[16] - q[6], q[17] - q[7]).normalize();
                if (!Float.isFinite(n.x + n.y + n.z)) n.set(0, 1, 0);
                for (int i = 0; i < 20; i += 5) {
                    out.addVertex(matrix, q[i], q[i + 1], q[i + 2]).setColor(255, 255, 255, 255)
                            .setUv(q[i + 3], q[i + 4]).setOverlay(OverlayTexture.NO_OVERLAY).setLight(glow)
                            .setNormal(matrix, n.x, n.y, n.z);
                }
            }
        }
        for (Bone child : bone.children) draw(child, stack, buffers, light, pose);
        stack.popPose();
    }
}
