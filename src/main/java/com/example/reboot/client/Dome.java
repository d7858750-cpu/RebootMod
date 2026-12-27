package com.example.reboot.client;

import com.example.reboot.Gear;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import java.util.*;

// Сотовый силовой купол
public class Dome {
    private static final int LIFE = 120;
    private static int left;
    private static final List<Vec3[]> FACES = new ArrayList<>(); // треугольники оболочки
    private static final List<Vec3[]> EDGES = new ArrayList<>(); // рёбра сот
    private static final Set<Vec3> NODES = new LinkedHashSet<>();

    public static void start() { left = LIFE; }

    public static void init() {
        build();
        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            if (mc.level == null) left = 0;
            else if (left > 0 && !mc.isPaused()) {
                left--;
                if (mc.player != null && !Gear.fullTitan(mc.player)) left = 0;
            }
        });
        WorldRenderEvents.AFTER_ENTITIES.register(Dome::render);
    }

    // икосаэдр, разделённый дважды; соты соединяют центры соседних треугольников
    private static void build() {
        double t = (1 + Math.sqrt(5)) / 2;
        double[][] v = {{-1,t,0},{1,t,0},{-1,-t,0},{1,-t,0},{0,-1,t},{0,1,t},{0,-1,-t},{0,1,-t},{t,0,-1},{t,0,1},{-t,0,-1},{-t,0,1}};
        int[][] f = {{0,11,5},{0,5,1},{0,1,7},{0,7,10},{0,10,11},{1,5,9},{5,11,4},{11,10,2},{10,7,6},{7,1,8},
                {3,9,4},{3,4,2},{3,2,6},{3,6,8},{3,8,9},{4,9,5},{2,4,11},{6,2,10},{8,6,7},{9,8,1}};
        for (int[] i : f) split(vec(v[i[0]]), vec(v[i[1]]), vec(v[i[2]]), 2);
        Map<String, Vec3> seen = new HashMap<>();
        for (Vec3[] face : FACES) {
            Vec3 center = face[0].add(face[1]).add(face[2]).normalize();
            for (int i = 0; i < 3; i++) {
                Vec3 m = face[i].add(face[(i + 1) % 3]);
                String key = Math.round(m.x * 1000) + "," + Math.round(m.y * 1000) + "," + Math.round(m.z * 1000);
                Vec3 other = seen.putIfAbsent(key, center);
                if (other != null) {
                    EDGES.add(new Vec3[]{other, center});
                    if (EDGES.size() % 5 == 0) NODES.add(center);
                }
            }
        }
    }

    private static Vec3 vec(double[] a) { return new Vec3(a[0], a[1], a[2]).normalize(); }

    private static void split(Vec3 a, Vec3 b, Vec3 c, int depth) {
        if (depth == 0) { FACES.add(new Vec3[]{a, b, c}); return; }
        Vec3 ab = a.add(b).normalize(), bc = b.add(c).normalize(), ca = c.add(a).normalize();
        split(a, ab, ca, depth - 1);
        split(ab, b, bc, depth - 1);
        split(ca, bc, c, depth - 1);
        split(ab, bc, ca, depth - 1);
    }

    private static void render(WorldRenderContext ctx) {
        Minecraft mc = Minecraft.getInstance();
        if (left <= 0 || mc.player == null || ctx.consumers() == null || ctx.matrixStack() == null) return;
        float partial = ctx.tickCounter().getGameTimeDeltaPartialTick(false);
        float age = LIFE - left + partial;
        float grow = Math.min(1f, age / 8f), fade = Math.min(1f, Math.max(0f, left - partial) / 15f);
        if (mc.options.getCameraType().isFirstPerson()) fade *= 0.45f;
        double radius = 1.8 * (grow * (2 - grow));
        Vec3 c = mc.player.getPosition(partial).add(0, 1, 0).subtract(ctx.camera().getPosition());
        Matrix4f m = ctx.matrixStack().last().pose();
        VertexConsumer out = ctx.consumers().getBuffer(RenderType.debugQuads());
        double spin = age * 0.01, cos = Math.cos(spin), sin = Math.sin(spin);

        for (Vec3[] face : FACES) {
            Vec3 a = at(c, face[0], radius, cos, sin), b = at(c, face[1], radius, cos, sin),
                    d = at(c, face[2], radius, cos, sin);
            quad(out, m, a, b, d, d, 150, 60, 255, (int) (22 * fade));
        }
        int glow = (int) ((190 + 50 * Math.sin(age * 0.25)) * fade);
        for (Vec3[] edge : EDGES) {
            Vec3 a = at(c, edge[0], radius, cos, sin), b = at(c, edge[1], radius, cos, sin);
            Vec3 side = b.subtract(a).cross(a.subtract(c)).normalize();
            ribbon(out, m, a, b, side.scale(0.035), 160, 70, 255, glow / 4); // ореол
            ribbon(out, m, a, b, side.scale(0.009), 210, 160, 255, glow);    // яркая линия
        }
        for (Vec3 node : NODES) {
            Vec3 p = at(c, node, radius, cos, sin);
            Vec3 u = p.subtract(c).cross(new Vec3(0, 1, 0)).normalize();
            Vec3 w = p.subtract(c).cross(u).normalize();
            double s = 0.035;
            quad(out, m, p.add(u.scale(s)), p.add(w.scale(s)), p.subtract(u.scale(s)), p.subtract(w.scale(s)),
                    245, 225, 255, (int) (255 * fade));
        }
    }

    private static Vec3 at(Vec3 c, Vec3 n, double r, double cos, double sin) {
        return c.add((n.x * cos - n.z * sin) * r, n.y * r, (n.x * sin + n.z * cos) * r);
    }

    private static void ribbon(VertexConsumer o, Matrix4f m, Vec3 a, Vec3 b, Vec3 s, int r, int g, int bl, int al) {
        quad(o, m, a.add(s), b.add(s), b.subtract(s), a.subtract(s), r, g, bl, al);
    }

    private static void quad(VertexConsumer o, Matrix4f m, Vec3 a, Vec3 b, Vec3 c, Vec3 d,
                             int r, int g, int bl, int al) {
        for (Vec3 p : new Vec3[]{a, b, c, d}) {
            o.addVertex(m, (float) p.x, (float) p.y, (float) p.z).setColor(r, g, bl, al);
        }
    }
}
