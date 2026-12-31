package com.example.reboot;

import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.itemgroup.v1.FabricItemGroup;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.commands.Commands;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

public class Skills {
    public static final String[] NAMES = {"lag", "rollback", "glitch", "hack", "phantom"};
    public static final int[] COST = {3, 7, 5, 10, 8}; // в уровнях опыта

    private static ResourceLocation id(String s) { return ResourceLocation.fromNamespaceAndPath(Reboot.ID, s); }

    public record Learn(int skill) implements CustomPacketPayload {
        public static final Type<Learn> TYPE = new Type<>(id("learn"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Learn> CODEC =
                StreamCodec.composite(ByteBufCodecs.VAR_INT, Learn::skill, Learn::new);
        @Override public Type<Learn> type() { return TYPE; }
    }

    public record Sync(int mask) implements CustomPacketPayload {
        public static final Type<Sync> TYPE = new Type<>(id("skills"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Sync> CODEC =
                StreamCodec.composite(ByteBufCodecs.VAR_INT, Sync::mask, Sync::new);
        @Override public Type<Sync> type() { return TYPE; }
    }

    public static boolean has(ServerPlayer p, int skill) {
        return p.getTags().contains("reboot.skill." + NAMES[skill]);
    }

    // проверка перед использованием: скилы брони (5 и 6) изучать не нужно
    public static boolean allowed(ServerPlayer p, int skill) {
        if (!isClass(p, "cyborg")) {
            p.displayClientMessage(Component.translatable("msg.reboot.cyborgonly"), true);
            return false;
        }
        if (skill >= NAMES.length || has(p, skill)) return true;
        p.displayClientMessage(Component.translatable("msg.reboot.locked"), true);
        return false;
    }

    public static boolean isClass(ServerPlayer p, String name) {
        return p.getTags().contains("reboot.class." + name);
    }

    private static int setClass(ServerPlayer p, String name) {
        Dragon.stop(p);
        p.removeTag("reboot.class.dragon");
        p.removeTag("reboot.class.cyborg");
        p.addTag("reboot.class." + name);
        sync(p);
        p.displayClientMessage(Component.translatable("class.reboot." + name), false);
        return 1;
    }

    private static void sync(ServerPlayer p) {
        int mask = 0;
        for (int i = 0; i < NAMES.length; i++) if (has(p, i)) mask |= 1 << i;
        if (p.getTags().contains("reboot.secret")) mask |= 1 << 5;
        if (isClass(p, "dragon")) mask |= 1 << 8;
        if (isClass(p, "cyborg")) mask |= 1 << 9;
        ServerPlayNetworking.send(p, new Sync(mask));
    }

    private static void learn(ServerPlayer p, int skill) {
        if (skill == 100) { Secret.open(p); return; }
        if (skill == 200 || skill == 201) { // выбрать можно только один раз
            if (!isClass(p, "dragon") && !isClass(p, "cyborg")) setClass(p, skill == 200 ? "dragon" : "cyborg");
            return;
        }
        if (skill == 101) { Dragon.toggle(p); return; }
        if (skill == 102) { Dragon.breathe(p); return; }
        if (!isClass(p, "cyborg")) {
            p.displayClientMessage(Component.translatable("msg.reboot.cyborgonly"), true);
            return;
        }
        if (skill == 5) { // секрет: нужны все пять скилов
            for (int i = 0; i < NAMES.length; i++) if (!has(p, i)) return;
            p.addTag("reboot.secret");
            sync(p);
            return;
        }
        if (skill < 0 || skill >= NAMES.length || has(p, skill)) return;
        if (!p.isCreative()) {
            if (p.experienceLevel < COST[skill]) return;
            p.giveExperienceLevels(-COST[skill]);
        }
        p.addTag("reboot.skill." + NAMES[skill]);
        sync(p);
    }

    private static int setAll(ServerPlayer p, boolean on) {
        for (String n : NAMES) {
            if (on) p.addTag("reboot.skill." + n);
            else p.removeTag("reboot.skill." + n);
        }
        if (on) p.addTag("reboot.secret");
        else p.removeTag("reboot.secret");
        sync(p);
        return 1;
    }

    private static void award(ServerPlayer p, String name) {
        AdvancementHolder a = p.server.getAdvancements().get(id(name));
        if (a != null) p.getAdvancements().award(a, "done");
    }

    public static void init() {
        PayloadTypeRegistry.playC2S().register(Learn.TYPE, Learn.CODEC);
        PayloadTypeRegistry.playS2C().register(Sync.TYPE, Sync.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(Learn.TYPE, (m, ctx) -> learn(ctx.player(), m.skill()));
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> sync(handler.player));
        // изученное не пропадает после смерти
        ServerPlayerEvents.COPY_FROM.register((oldP, newP, alive) ->
                oldP.getTags().stream().filter(t -> t.startsWith("reboot.")).forEach(newP::addTag));
        ServerPlayerEvents.AFTER_RESPAWN.register((oldP, newP, alive) -> sync(newP));

        CommandRegistrationCallback.EVENT.register((dispatcher, access, env) -> dispatcher.register(
                Commands.literal("reboot").requires(s -> s.hasPermission(2))
                        .then(Commands.literal("class")
                                .then(Commands.literal("dragon").executes(c -> setClass(c.getSource().getPlayerOrException(), "dragon")))
                                .then(Commands.literal("cyborg").executes(c -> setClass(c.getSource().getPlayerOrException(), "cyborg"))))
                        .then(Commands.literal("unlock").executes(c -> setAll(c.getSource().getPlayerOrException(), true)))
                        .then(Commands.literal("reset").executes(c -> setAll(c.getSource().getPlayerOrException(), false)))));

        // достижения: полный сет брони + изученный скил
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            if (server.getTickCount() % 20 != 0) return;
            for (ServerPlayer p : server.getPlayerList().getPlayers()) {
                if (!Gear.fullTitan(p) && !Gear.fullCyber(p)) continue;
                for (int i = 0; i < NAMES.length; i++) {
                    if (has(p, i)) { award(p, "root"); award(p, NAMES[i]); }
                }
            }
        });

        // своя вкладка в креативе
        Registry.register(BuiltInRegistries.CREATIVE_MODE_TAB, id("tab"), FabricItemGroup.builder()
                .title(Component.translatable("itemGroup.reboot"))
                .icon(() -> new ItemStack(Gear.GLASSES))
                .displayItems((params, out) -> {
                    out.accept(Guns.PISTOL); out.accept(Guns.REVOLVER); out.accept(Guns.SHOTGUN);
                    out.accept(Guns.PISTOL_AMMO); out.accept(Guns.REVOLVER_AMMO); out.accept(Guns.SHELLS);
                    out.accept(Weapons.SWORD); out.accept(Weapons.SCYTHE);
                    out.accept(Secret.PROJECTOR);
                    for (var ghost : Secret.GHOSTS) out.accept(ghost);
                    out.accept(Gear.GLASSES); out.accept(Gear.CHEST); out.accept(Gear.LEGS); out.accept(Gear.BOOTS);
                    out.accept(Gear.T_HELMET); out.accept(Gear.T_CHEST); out.accept(Gear.T_LEGS); out.accept(Gear.T_BOOTS);
                }).build());
    }
}
