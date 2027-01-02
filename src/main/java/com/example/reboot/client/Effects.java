package com.example.reboot.client;

import com.example.reboot.FxMsg;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import java.util.ArrayList;
import java.util.List;

public class Effects {
    private static final class Fx {
        final FxMsg msg; final int life; int age;
        Fx(FxMsg m) { msg = m; life = m.kind() == 3 ? 30 : m.kind() == 4 ? 4 : 16; }
    }
    private static final List<Fx> LIVE = new ArrayList<>();
    private static VertexConsumer out;
    private static Matrix4f mat;
    private static int red, green, blue;

    public static void init() {
        ClientPlayNetworking.registerGlobalReceiver(FxMsg.TYPE, (msg, context) -> {
            if (msg.kind() >= 10) IceFx.add(msg);
            else LIVE.add(new Fx(msg));
        });
        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            if (mc.level == null) LIVE.clear();
            else if (!mc.isPaused()) LIVE.removeIf(f -> ++f.age >= f.life);
        });
        WorldRenderEvents.AFTER_ENTITIES.register(Effects::render);
        IceFx.register();
    }

    // плавный перелив от голубого к белому
    public static int[] shimmer(double time) {
        double k = 0.5 + 0.5 * Math.sin(time * 0.2);
        return new int[]{(int) (90 + 165 * k), (int) (200 + 55 * k), 255};
    }

    private static void render(WorldRenderContext ctx) {
        if (LIVE.isEmpty() || ctx.consumers() == null || ctx.matrixStack() == null) return;
        float partial = ctx.tickCounter().getGameTimeDeltaPartialTick(false);
        out = ctx.consumers().getBuffer(RenderType.debugQuads());
        mat = ctx.matrixStack().last().pose();
        Vec3 cam = ctx.camera().getPosition();
        for (Fx f : LIVE) {
            float age = f.age + partial, t = Math.min(1f, age / f.life);
            int alpha = (int) (255 * (1 - t * t));
            Vec3 a = f.msg.a().subtract(cam), b = f.msg.b().subtract(cam);
            double size = f.msg.size();
            red = 60; green = 170; blue = 255;
            switch (f.msg.kind()) {
                case 0 -> { // расходящиеся шестиугольники
                    double r = size * (0.3 + 0.7 * Math.sqrt(t));
                    polygon(a, r, 6, age * 0.08, 0.05, alpha);
                    polygon(a, r * 0.75, 6, -age * 0.08, 0.025, alpha / 2);
                    for (int i = 0; i < 6; i++) dot(around(a, r, age * 0.08 + i * Math.PI / 3), 0.07, alpha);
                }
                case 1 -> { // луч с бегущими импульсами
                    line(a, b, 0.07, alpha / 4);
                    line(a, b, 0.015, alpha);
                    for (int i = 0; i < 4; i++) dot(a.lerp(b, (age * 0.07 + i * 0.25) % 1.0), 0.09, alpha);
                }
                case 2 -> { // сотовый столб и осколки
                    for (int i = 0; i < 4; i++) polygon(a.add(0, i * 0.65, 0), 0.8, 6, age * (i % 2 == 0 ? 0.15 : -0.15), 0.025, alpha);
                    for (int i = 0; i < 14; i++) {
                        double ang = i * 2.4, r = 0.5 + t * 1.2;
                        dot(around(a, r, ang).add(0, (i % 7) * 0.3 + t * 0.6, 0), 0.08 * (1 - t), alpha);
                    }
                }
                case 4 -> {
                    red = size == 1 ? 90 : size == 2 ? 180 : 255;
                    green = size == 1 ? 230 : size == 2 ? 100 : 170;
                    blue = size == 3 ? 60 : 255;
                    line(a.lerp(b, Math.min(0.9, t * 0.8)), b, 0.012 * size, alpha);
                    dot(b, 0.07 * size, alpha);
                }
                default -> { // клон собирается из света
                    int[] c = shimmer(age);
                    red = c[0]; green = c[1]; blue = c[2];
                    double rise = Math.min(1.0, age / 18.0);
                    for (int i = 0; i < 6; i++) {
                        Vec3 p = around(a, 0.9 - 0.3 * rise, age * 0.2 + i * Math.PI / 3);
                        line(p, p.add(0, 2.3 * rise, 0), 0.02, alpha);
                        dot(p.add(0, 2.3 * rise, 0), 0.09, alpha);
                    }
                    for (int i = 0; i < 5; i++) polygon(a.add(0, i * 0.55 * rise, 0), 0.9 - 0.3 * rise, 6, age * 0.2, 0.018, alpha / 2);
                    polygon(a.add(0, 0.05, 0), 0.3 + 1.4 * t, 12, -age * 0.1, 0.04, alpha);
                }
            }
        }
    }

    private static Vec3 around(Vec3 c, double r, double angle) {
        return c.add(Math.cos(angle) * r, 0, Math.sin(angle) * r);
    }

    private static void polygon(Vec3 c, double r, int sides, double turn, double width, int alpha) {
        for (int i = 0; i < sides; i++) {
            Vec3 a = around(c, r, turn + i * 2 * Math.PI / sides), b = around(c, r, turn + (i + 1) * 2 * Math.PI / sides);
            line(a, b, width * 3, alpha / 4);
            line(a, b, width, alpha);
        }
    }

    // две скрещённые ленты, чтобы линию было видно с любой стороны
    private static void line(Vec3 a, Vec3 b, double w, int alpha) {
        Vec3 dir = b.subtract(a);
        Vec3 s = dir.cross(a.add(b)).normalize().scale(w);
        quad(a.add(s), b.add(s), b.subtract(s), a.subtract(s), alpha);
    }

    private static void dot(Vec3 p, double s, int alpha) {
        Vec3 u = p.cross(new Vec3(0, 1, 0)).normalize().scale(s), v = p.cross(u).normalize().scale(s);
        quad(p.add(u), p.add(v), p.subtract(u), p.subtract(v), alpha);
    }

    private static void quad(Vec3 a, Vec3 b, Vec3 c, Vec3 d, int alpha) {
        for (Vec3 p : new Vec3[]{a, b, c, d}) {
            out.addVertex(mat, (float) p.x, (float) p.y, (float) p.z).setColor(red, green, blue, alpha);
        }
    }
}
