package com.example.reboot;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.item.*;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.TransparentBlock;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.phys.Vec3;
import java.util.*;

public class Secret {
    public static final String[] BLOCK_NAMES = {"stone", "cobblestone", "planks", "log", "bricks", "glass", "dirt", "quartz"};
    public static final Block[] GHOSTS = new Block[BLOCK_NAMES.length];
    public static Item PROJECTOR;
    public static final ResourceKey<Level> DIM = ResourceKey.create(Registries.DIMENSION, id("phantom"));
    private static final Map<UUID, Long> READY = new HashMap<>();

    public static final EntityType<Portal> PORTAL = Registry.register(BuiltInRegistries.ENTITY_TYPE, id("portal"),
            EntityType.Builder.of(Portal::new, MobCategory.MISC).sized(1.2f, 2.8f).clientTrackingRange(8)
                    .noSave().build("portal"));

    static ResourceLocation id(String s) { return ResourceLocation.fromNamespaceAndPath(Reboot.ID, s); }

    public static void init() {
        for (int i = 0; i < GHOSTS.length; i++) {
            ResourceLocation key = id("ghost_" + BLOCK_NAMES[i]);
            Block b = new TransparentBlock(BlockBehaviour.Properties.of().strength(0.4f).noOcclusion()) {};
            GHOSTS[i] = Registry.register(BuiltInRegistries.BLOCK, key, b);
            Registry.register(BuiltInRegistries.ITEM, key, new BlockItem(b, new Item.Properties()));
        }
        PROJECTOR = Registry.register(BuiltInRegistries.ITEM, id("projector"), new Projector());

        // в личном измерении всегда стоит портал домой, из пустоты возвращает в центр
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            ServerLevel l = server.getLevel(DIM);
            if (l == null) return;
            for (ServerPlayer p : l.players()) {
                BlockPos c = center(p);
                if (p.getY() < 30) {
                    p.teleportTo(l, c.getX() + 0.5, 65, c.getZ() + 4.5, 180, 0);
                    p.resetFallDistance();
                }
                if (server.getTickCount() % 20 == 0 && l.isLoaded(c)
                        && l.getEntitiesOfClass(Portal.class, new net.minecraft.world.phys.AABB(c).inflate(2)).isEmpty()) {
                    spawn(l, Vec3.atBottomCenterOf(c.above()), p.getUUID(), true);
                }
            }
        });
    }

    // у каждого игрока свой остров, далеко от остальных
    private static BlockPos center(ServerPlayer p) {
        return new BlockPos(Math.floorMod(p.getUUID().hashCode(), 2000) * 2000, 64, 0);
    }

    public static void open(ServerPlayer p) {
        if (!p.getTags().contains("reboot.secret")) return;
        long now = p.server.overworld().getGameTime();
        if (now < READY.getOrDefault(p.getUUID(), 0L) && READY.get(p.getUUID()) - now <= 200) return;
        READY.put(p.getUUID(), now + 200);
        Vec3 look = p.getLookAngle();
        Vec3 pos = p.position().add(new Vec3(look.x, 0, look.z).normalize().scale(3));
        spawn(p.serverLevel(), pos, p.getUUID(), p.level().dimension() == DIM);
        net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking.send(p, new CooldownSync(7, 200));
    }

    private static void spawn(ServerLevel l, Vec3 pos, UUID owner, boolean home) {
        Portal portal = PORTAL.create(l);
        if (portal == null) return;
        portal.owner = owner;
        portal.home = home;
        portal.permanent = home && l.dimension() == DIM && pos.y == 65;
        portal.setPos(pos);
        l.addFreshEntity(portal);
        l.playSound(null, pos.x, pos.y, pos.z, SoundEvents.END_PORTAL_SPAWN, SoundSource.PLAYERS, 0.4f, 1.6f);
    }

    private static void enter(ServerPlayer p) {
        ServerLevel l = p.server.getLevel(DIM);
        if (l == null) return;
        // запоминаем, откуда пришли
        p.getTags().removeIf(t -> t.startsWith("reboot.ret|"));
        p.addTag("reboot.ret|" + p.level().dimension().location() + "|" + p.getX() + "|" + p.getY() + "|" + p.getZ());
        BlockPos c = center(p);
        l.getChunkAt(c);
        if (l.getBlockState(c).isAir()) build(l, c);
        refill(l, c.offset(4, 1, 0));
        p.teleportTo(l, c.getX() + 0.5, 65, c.getZ() + 4.5, 180, 0);
    }

    private static void leave(ServerPlayer p) {
        ServerLevel target = p.server.overworld();
        Vec3 pos = Vec3.atBottomCenterOf(target.getSharedSpawnPos());
        for (String tag : p.getTags()) {
            if (!tag.startsWith("reboot.ret|")) continue;
            String[] s = tag.split("\\|");
            ServerLevel saved = p.server.getLevel(ResourceKey.create(Registries.DIMENSION, ResourceLocation.parse(s[1])));
            if (saved != null) {
                target = saved;
                pos = new Vec3(Double.parseDouble(s[2]), Double.parseDouble(s[3]), Double.parseDouble(s[4]));
            }
        }
        p.teleportTo(target, pos.x, pos.y, pos.z, p.getYRot(), p.getXRot());
    }

    private static void build(ServerLevel l, BlockPos c) {
        for (int x = -9; x <= 9; x++) {
            for (int z = -9; z <= 9; z++) {
                if (x * x + z * z > 85) continue;
                l.setBlockAndUpdate(c.offset(x, 0, z), GHOSTS[x * x + z * z > 60 ? 7 : 0].defaultBlockState());
            }
        }
    }

    // сундук с призрачными блоками и проектором
    private static void refill(ServerLevel l, BlockPos pos) {
        if (l.getBlockState(pos).isAir()) l.setBlockAndUpdate(pos, Blocks.CHEST.defaultBlockState());
        if (!(l.getBlockEntity(pos) instanceof ChestBlockEntity chest)) return;
        for (int i = 0; i < GHOSTS.length; i++) {
            if (chest.getItem(i).isEmpty()) chest.setItem(i, new ItemStack(GHOSTS[i], 64));
        }
        if (chest.getItem(8).isEmpty()) chest.setItem(8, new ItemStack(PROJECTOR));
    }

    public static class Portal extends Entity {
        UUID owner;
        boolean home, permanent;

        public Portal(EntityType<? extends Portal> type, Level level) { super(type, level); }

        @Override protected void defineSynchedData(SynchedEntityData.Builder builder) {}
        @Override protected void readAdditionalSaveData(CompoundTag tag) {}
        @Override protected void addAdditionalSaveData(CompoundTag tag) {}

        @Override
        public void tick() {
            super.tick();
            if (level().isClientSide) return;
            if (!permanent && tickCount > 200) { discard(); return; }
            if (tickCount < 15) return;
            for (ServerPlayer p : ((ServerLevel) level()).players()) {
                if (!p.getUUID().equals(owner) || !p.getBoundingBox().intersects(getBoundingBox().deflate(0.25, 0, 0.25))) continue;
                if (level().dimension() == DIM) leave(p);
                else enter(p);
                if (!permanent) discard();
                return;
            }
        }
    }

    // Проектор: два угла сохраняют постройку из призрачных блоков, следующий клик переносит её
    static class Projector extends Item {
        Projector() { super(new Item.Properties().stacksTo(1)); }

        @Override
        public InteractionResult useOn(UseOnContext ctx) {
            Level level = ctx.getLevel();
            if (level.isClientSide || ctx.getPlayer() == null) return InteractionResult.SUCCESS;
            ItemStack stack = ctx.getItemInHand();
            CompoundTag tag = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
            BlockPos clicked = ctx.getClickedPos();
            String message;
            if (tag.contains("build")) {
                BlockPos origin = clicked.relative(ctx.getClickedFace());
                ListTag list = tag.getList("build", Tag.TAG_INT_ARRAY);
                for (int i = 0; i < list.size(); i++) {
                    int[] b = list.getIntArray(i);
                    if (!level.getBlockState(origin.offset(b[0], b[1], b[2])).canBeReplaced()) {
                        ctx.getPlayer().displayClientMessage(Component.translatable("msg.reboot.blocked"), true);
                        return InteractionResult.SUCCESS;
                    }
                }
                for (int i = 0; i < list.size(); i++) {
                    int[] b = list.getIntArray(i);
                    level.setBlockAndUpdate(origin.offset(b[0], b[1], b[2]), GHOSTS[b[3]].defaultBlockState());
                }
                tag.remove("build");
                message = "msg.reboot.placed";
            } else if (!tag.contains("corner")) {
                tag.putLong("corner", clicked.asLong());
                message = "msg.reboot.corner";
            } else {
                BlockPos a = BlockPos.of(tag.getLong("corner"));
                tag.remove("corner");
                BlockPos min = BlockPos.min(a, clicked), max = BlockPos.max(a, clicked);
                if (max.getX() - min.getX() > 31 || max.getY() - min.getY() > 31 || max.getZ() - min.getZ() > 31) {
                    message = "msg.reboot.toobig";
                } else {
                    ListTag list = new ListTag();
                    for (BlockPos pos : BlockPos.betweenClosed(min, max)) {
                        for (int i = 0; i < GHOSTS.length; i++) {
                            if (!level.getBlockState(pos).is(GHOSTS[i])) continue;
                            list.add(new net.minecraft.nbt.IntArrayTag(new int[]{
                                    pos.getX() - min.getX(), pos.getY() - min.getY(), pos.getZ() - min.getZ(), i}));
                            level.removeBlock(pos, false);
                        }
                    }
                    if (!list.isEmpty()) tag.put("build", list);
                    message = list.isEmpty() ? "msg.reboot.empty" : "msg.reboot.saved";
                }
            }
            stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
            ctx.getPlayer().displayClientMessage(Component.translatable(message), true);
            return InteractionResult.SUCCESS;
        }
    }
}
