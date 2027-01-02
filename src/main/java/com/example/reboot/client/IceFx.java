package com.example.reboot.client;

import com.example.reboot.FxMsg;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import java.util.ArrayList;
import java.util.List;

// Кристаллы, снежинки и метель: всё объёмное, без колец и лучей киборга
public class IceFx {
    private static final class Live {
        final FxMsg m; final int life; int age;
        Live(FxMsg m) {
            this.m = m;
            life = switch (m.kind()) {
                case 10, 16 -> 14; case 11 -> 50; case 13 -> (int) m.size(); case 14 -> (int) m.b().x;
                case 15 -> 40; case 17 -> 18; case 18 -> 70; case 19 -> 8; case 20 -> 46; case 22 -> 22; default -> 20;
            };
        }
    }

    private static final List<Live> LIVE = new ArrayList<>();
    private static VertexConsumer out;
    private static Matrix4f mat;

    static void add(FxMsg m) { LIVE.add(new Live(m)); }

    public static void register() {
        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            if (mc.level == null) LIVE.clear();
            else if (!mc.isPaused()) LIVE.removeIf(f -> ++f.age >= f.life);
        });
        WorldRenderEvents.AFTER_ENTITIES.register(IceFx::render);
    }

    private static double rand(int i) {
        double v = Math.sin(i * 12.9898) * 43758.5453;
        return v - Math.floor(v);
    }

    private static Vec3 around(Vec3 c, double r, double a) { return c.add(Math.cos(a) * r, 0, Math.sin(a) * r); }

    private static void quad(Vec3 a, Vec3 b, Vec3 c, Vec3 d, int r, int g, int bl, int al) {
        for (Vec3 p : new Vec3[]{a, b, c, d}) {
            out.addVertex(mat, (float) p.x, (float) p.y, (float) p.z).setColor(r, g, bl, al);
        }
    }

    // гранёный кристалл от основания к острию
    private static void crystal(Vec3 base, Vec3 tip, double radius, int alpha) {
        Vec3 axis = tip.subtract(base);
        if (alpha <= 0 || axis.lengthSqr() < 1e-4) return;
        Vec3 u = axis.cross(Math.abs(axis.normalize().y) > 0.9 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0)).normalize();
        Vec3 v = axis.cross(u).normalize(), mid = base.add(axis.scale(0.3));
        for (int i = 0; i < 6; i++) {
            double a = i * Math.PI / 3, b = (i + 1) * Math.PI / 3;
            Vec3 p = mid.add(u.scale(Math.cos(a) * radius)).add(v.scale(Math.sin(a) * radius));
            Vec3 q = mid.add(u.scale(Math.cos(b) * radius)).add(v.scale(Math.sin(b) * radius));
            int shade = i % 3;
            quad(tip, p, q, q, 120 + shade * 50, 210 + shade * 20, 255, alpha);
            quad(base, p, q, q, 40 + shade * 30, 120 + shade * 35, 230, alpha);
        }
    }

    private static void flat(Vec3 a, Vec3 b, double w, int alpha) {
        Vec3 s = b.subtract(a).cross(new Vec3(0, 1, 0)).normalize().scale(w);
        quad(a.add(s), b.add(s), b.subtract(s), a.subtract(s), 190, 240, 255, alpha);
    }

    // снежинка на земле: шесть лучей с веточками
    private static void snowflake(Vec3 c, double r, double turn, int alpha) {
        for (int i = 0; i < 6; i++) {
            double a = turn + i * Math.PI / 3;
            flat(c, around(c, r, a), 0.07, alpha);
            for (double k : new double[]{0.45, 0.72}) {
                Vec3 p = around(c, r * k, a);
                flat(p, around(p, r * 0.22, a + 0.8), 0.045, alpha);
                flat(p, around(p, r * 0.22, a - 0.8), 0.045, alpha);
            }
        }
    }

    // снежинки в воздухе, кружащиеся столбом
    private static void snow(Vec3 c, double radius, double height, int count, double time, int alpha) {
        for (int i = 0; i < count; i++) {
            double a = rand(i) * 6.28 + time * (0.08 + rand(i + 7) * 0.12);
            double r = radius * (0.3 + 0.7 * rand(i + 3));
            Vec3 p = around(c, r, a).add(0, (rand(i + 5) * height + time * 0.05) % height, 0);
            double s = 0.035 + rand(i + 9) * 0.05;
            quad(p.add(s, 0, 0), p.add(0, s, 0), p.add(-s, 0, 0), p.add(0, -s, 0), 235, 250, 255, alpha);
            quad(p.add(0, 0, s), p.add(0, s, 0), p.add(0, 0, -s), p.add(0, -s, 0), 235, 250, 255, alpha);
        }
    }

    // кольцо шипов радиуса r, каждый наклонён наружу
    private static void crown(Vec3 c, double r, int count, double height, int seed, int alpha) {
        for (int i = 0; i < count; i++) {
            double a = i * 6.28 / count + rand(seed + i) * 0.4;
            Vec3 base = around(c, r, a);
            double h = height * (0.6 + 0.7 * rand(seed + i + 31));
            crystal(base, around(base, h * 0.35, a).add(0, h, 0), h * 0.16, alpha);
        }
    }

    private static void render(WorldRenderContext ctx) {
        if (LIVE.isEmpty() || ctx.consumers() == null || ctx.matrixStack() == null) return;
        float partial = ctx.tickCounter().getGameTimeDeltaPartialTick(false);
        out = ctx.consumers().getBuffer(RenderType.debugQuads());
        mat = ctx.matrixStack().last().pose();
        Vec3 cam = ctx.camera().getPosition();
        for (Live f : LIVE) {
            double age = f.age + partial, left = f.life - age;
            int alpha = (int) (215 * Mth.clamp(left / 8.0, 0, 1));
            Vec3 a = f.m.a().subtract(cam), b = f.m.b().subtract(cam);
            double size = f.m.size();
            switch (f.m.kind()) {
                case 10 -> { // копьё с витыми осколками
                    double dist = f.m.a().distanceTo(f.m.b()), t = Math.min(1, age * 2.5 / Math.max(1, dist));
                    Vec3 dir = b.subtract(a).normalize(), head = a.lerp(b, t);
                    crystal(head.subtract(dir.scale(2.6)), head.add(dir.scale(0.4)), 0.22, alpha);
                    for (int i = 0; i < 10; i++) {
                        Vec3 p = head.subtract(dir.scale(1.5 + i * 0.45)).add(0, Math.sin(age + i) * 0.3, Math.cos(age + i) * 0.3);
                        crystal(p, p.add(dir.scale(0.35)), 0.06, alpha * (10 - i) / 10);
                    }
                }
                case 11 -> { // волна шипов
                    double reach = Math.min(size, age / 2.0);
                    snowflake(a.add(0, 0.05, 0), reach, 0, alpha);
                    for (int ring = 1; ring <= (int) reach; ring++) {
                        double rise = Math.min(1, (age - ring * 2) / 4.0);
                        if (rise > 0) crown(a, ring, 4 + ring * 3, (0.5 + ring * 0.13) * rise, ring * 50, alpha);
                    }
                }
                case 13 -> { // броня: кристаллы вращаются вокруг игрока
                    var e = Minecraft.getInstance().level.getEntity((int) f.m.b().x);
                    if (e == null) break;
                    Vec3 c = e.getPosition(partial).subtract(cam);
                    for (int i = 0; i < 8; i++) {
                        Vec3 p = around(c, 0.95, age * 0.12 + i * Math.PI / 4).add(0, 0.5 + (i % 2) * 0.8 + Math.sin(age * 0.2 + i) * 0.1, 0);
                        crystal(p.add(0, -0.3, 0), p.add(0, 0.5, 0), 0.13, alpha);
                    }
                }
                case 14 -> { // враг во льду
                    double w = f.m.b().y, grow = Math.min(1, age / 5);
                    crown(a, w * 0.7 + 0.2, 7, size * 0.85 * grow, 5, alpha * 3 / 4);
                    crown(a, w * 0.35, 4, size * 1.15 * grow, 40, alpha / 2);
                }
                case 15 -> { // ледяной путь
                    int count = (int) (a.distanceTo(b) * 2) + 1;
                    for (int i = 0; i <= count; i++) {
                        double rise = Mth.clamp((age - i * 0.4) / 3, 0, 1);
                        Vec3 p = a.lerp(b, (double) i / count);
                        if (rise > 0) crown(p, 0.5, 3, rise * 0.9, i * 9, alpha);
                        flat(a.lerp(b, Math.max(0, i - 1.0) / count).add(0, 0.04, 0), p.add(0, 0.04, 0), 0.45, alpha / 3);
                    }
                }
                case 16 -> { // глыба падает и раскалывается
                    Vec3 p = a.lerp(b, Math.min(1, age / 12)), dir = b.subtract(a).normalize();
                    crystal(p.subtract(dir.scale(2.2)), p.add(dir.scale(0.6)), 0.5, 230);
                    snow(p.subtract(dir.scale(2.5)), 0.6, 1.5, 12, age, 180);
                    if (age > 11) crown(b, 1.4, 9, 1.2, 70, 220);
                }
                case 17 -> { // ледяные серпы
                    Vec3 dir = b.add(cam).normalize(), side = dir.cross(new Vec3(0, 1, 0)).normalize();
                    for (int wave = 0; wave < 3; wave++) {
                        double d = (age - wave * 3) * 1.1;
                        if (d < 0) continue;
                        for (int i = -7; i <= 7; i++) {
                            Vec3 p = a.add(dir.scale(d - i * i * 0.05)).add(side.scale(i * (0.25 + d * 0.06)));
                            crystal(p.subtract(dir.scale(0.7)), p.add(dir.scale(0.5)), 0.2 - Math.abs(i) * 0.02, alpha);
                        }
                    }
                }
                case 18 -> { // абсолютный ноль
                    double grow = Math.min(1, age / 25), r = size * grow;
                    snowflake(a.add(0, 0.06, 0), r, age * 0.02, alpha);
                    snowflake(a.add(0, 9 - age * 0.05, 0), r * 0.7, -age * 0.03, alpha / 2);
                    snow(a, Math.max(1, r), 7, 260, age, alpha);
                    crown(a, r, 30, 2.8 * grow, 11, alpha);
                    crown(a, r * 0.6, 18, 1.6 * grow, 99, alpha);
                }
                case 19 -> { // дыхание: конус осколков и морозный туман
                    Vec3 dir = b.subtract(a);
                    for (int i = 0; i < 22; i++) {
                        double t = (rand(i) + age * 0.09) % 1.0, spread = t * 2.2;
                        Vec3 p = a.add(dir.scale(t)).add((rand(i + 1) - 0.5) * spread, (rand(i + 2) - 0.5) * spread,
                                (rand(i + 3) - 0.5) * spread);
                        crystal(p, p.add(dir.normalize().scale(0.25 + t)), 0.05 + t * 0.14, (int) (200 * (1 - t * 0.6)));
                        double s = 0.1 + t * 0.7;
                        quad(p.add(s, 0, 0), p.add(0, s, 0), p.add(-s, 0, 0), p.add(0, -s, 0), 200, 240, 255, 35);
                    }
                }
                case 20 -> { // превращение: вихрь, кокон изо льда, взрыв
                    double t = age / 30.0;
                    snowflake(a.add(0, 0.05, 0), 1 + 4 * Math.min(1, t), age * 0.08, alpha);
                    if (age < 30) {
                        snow(a, 3 - 2 * t, 5, 150, age * 4, 230);
                        for (int i = 0; i < 24; i++) {
                            double ang = i * 2.4 + age * 0.25, r = 4 - 3.2 * t;
                            Vec3 p = around(a, r, ang).add(0, (i % 8) * 0.45, 0);
                            crystal(p, p.add(0, 0.4 + t * 1.4, 0), 0.08 + t * 0.2, 220);
                        }
                    } else {
                        double burst = (age - 30) * 0.55;
                        for (int i = 0; i < 60; i++) {
                            double ang = i * 2.4, up = rand(i) * 2 - 0.4;
                            Vec3 dir = new Vec3(Math.cos(ang), up, Math.sin(ang)).normalize();
                            Vec3 p = a.add(0, 1.5, 0).add(dir.scale(burst));
                            crystal(p, p.add(dir.scale(0.9)), 0.17, alpha);
                        }
                        crown(a, 2.5 + burst * 0.3, 16, 1.8, 21, alpha);
                    }
                }
                case 22 -> snow(a.add(0, -0.5, 0), size, 3, 45, age * 2, alpha); // метель-аура
                default -> { // раскол
                    for (int i = 0; i < 20; i++) {
                        Vec3 dir = new Vec3(rand(i) - 0.5, rand(i + 20) - 0.3, rand(i + 40) - 0.5).normalize();
                        Vec3 p = a.add(dir.scale(age * 0.22 * size));
                        crystal(p, p.add(dir.scale(0.4 * size)), 0.09 * size, alpha);
                    }
                }
            }
        }
    }
}
