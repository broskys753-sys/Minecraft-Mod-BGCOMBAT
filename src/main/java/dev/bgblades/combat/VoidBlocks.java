package dev.bgblades.combat;

import dev.bgblades.BGBlades;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderGetter;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.boss.enderdragon.EndCrystal;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.decoration.HangingEntity;
import net.minecraft.world.entity.vehicle.AbstractMinecart;
import net.minecraft.world.entity.vehicle.Boat;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.lighting.LightEngine;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

/**
 * 0.146: the blocks the domain of Gojo (GojoVoidSystem) takes away for a while. All of them are written down before the first one goes, in the world's own
 * file (data/bgblades_void.dat, saved at once): whatever happens to the game meanwhile, the next time the world is opened they are put back.
 * They are changed in the chunk itself, without a word to their neighbours nor to the blocks: nothing drops, falls, flows, opens or empties itself.
 */
public final class VoidBlocks {
    private static final String FILE = "bgblades_void";
    private static final BlockState AIR = Blocks.AIR.defaultBlockState(), WALL = Blocks.BARRIER.defaultBlockState();
    /** Where the wall of blocks no one sees begins and ends (from its middle). */
    private static final double IN = -0.4, OUT = 1.2;
    private static final int CLEARED = 0, FLOOR = 1, SHELL = 2;

    private VoidBlocks() {}

    private static final class Cell {
        final BlockPos pos;
        BlockState was;
        CompoundTag tag;
        final int kind;
        final double far;
        boolean changed;
        /** What stands there meanwhile. */
        final BlockState now;

        Cell(BlockPos pos, BlockState was, CompoundTag tag, int kind, double far) {
            this.pos = pos;
            this.was = was;
            this.tag = tag;
            this.kind = kind;
            this.far = far;
            now = kind == CLEARED ? AIR : WALL;
        }
    }

    /** One domain's. */
    static final class Site {
        private final ServerLevel level;
        private final List<Cell> cells = new ArrayList<>();
        private final Map<BlockPos, Cell> at = new HashMap<>();
        /** Pictures, frames, boats...: away with the walls they hang on. */
        private final List<CompoundTag> things = new ArrayList<>();
        private int next, back;

        private Site(ServerLevel level) {
            this.level = level;
        }

        boolean holds(BlockPos p) {
            return at.containsKey(p);
        }

        /** Away with all that is nearer than r; whole = the wall that keeps everybody in and out as well. */
        void clear(double r, boolean whole) {
            boolean news = false;
            while (next < cells.size() && (whole || cells.get(next).far < r)) {
                Cell c = cells.get(next++);
                BlockState is = level.getBlockState(c.pos);
                if (is != c.was || c.was.hasBlockEntity()) {
                    // (somebody has changed it since it was written down, a chest has been used)
                    BlockEntity b = level.getBlockEntity(c.pos);
                    CompoundTag tag = b == null ? null : b.saveWithFullMetadata();
                    if (is != c.was || !java.util.Objects.equals(tag, c.tag)) {
                        c.was = is;
                        c.tag = tag;
                        news = true;
                    }
                }
                if (c.kind == FLOOR && solid(level, c)) continue;
                if (c.was == c.now) continue;
                put(level, c.pos, c.now, null);
                c.changed = true;
            }
            if (news) Book.of(level).setDirty();
        }

        /** The wall gives way: nothing keeps anybody any more. */
        void open() {
            for (Cell c : cells) if (c.changed && c.kind == SHELL) put(level, c.pos, AIR, null);
            // from the ground up, not too evenly
            RandomSource r = RandomSource.create(7);
            Map<Cell, Double> when = new IdentityHashMap<>();
            for (Cell c : cells) when.put(c, c.pos.getY() + 7.0 * r.nextDouble());
            cells.sort(Comparator.comparingDouble(when::get));
            back = 0;
        }

        /** Back again, a part of them every tick; true = all there. */
        boolean restore(int t, int ticks, Vec3 middle) {
            int upTo = (int) Math.ceil(cells.size() * Math.min(1.0, t / (double) ticks));
            List<LivingEntity> there = level.getEntitiesOfClass(LivingEntity.class, new AABB(middle, middle).inflate(26), e -> e.isAlive() && !e.isSpectator());
            while (back < upTo) {
                Cell c = cells.get(back++);
                if (!c.changed) continue;
                put(level, c.pos, c.was, c.tag);
                c.changed = false;
                for (LivingEntity e : there) if (!e.noPhysics && !c.was.getCollisionShape(level, c.pos).isEmpty() && e.getBoundingBox().intersects(new AABB(c.pos))) lift(e);
            }
            if (back < cells.size()) return false;
            rest();
            return true;
        }

        /** All at once (the world is being closed). */
        void now() {
            for (Cell c : cells) if (c.changed) {
                put(level, c.pos, c.was, c.tag);
                c.changed = false;
            }
            rest();
        }

        private void rest() {
            for (CompoundTag t : things) spawn(level, t);
            things.clear();
            Book book = Book.of(level);
            book.sites.remove(this);
            book.setDirty();
        }

        /** Never in the blocks that come back: on top of them. */
        private void lift(LivingEntity e) {
            AABB box = e.getBoundingBox().deflate(1e-3);
            for (double up = 0.5; up <= 48; up += 0.5) {
                AABB b = box.move(0, up, 0);
                if (!free(b)) continue;
                double y = Math.floor(e.getY() + up + 0.001);
                if (!free(box.move(0, y - e.getY(), 0))) y = e.getY() + up;
                if (e instanceof net.minecraft.server.level.ServerPlayer p) p.connection.teleport(p.getX(), y, p.getZ(), p.getYRot(), p.getXRot());
                else e.teleportTo(e.getX(), y, e.getZ());
                e.fallDistance = 0;
                return;
            }
        }

        /** No block there now, and none on its way back. */
        private boolean free(AABB b) {
            if (!level.noCollision(b)) return false;
            for (BlockPos p : BlockPos.betweenClosed(Mth.floor(b.minX), Mth.floor(b.minY), Mth.floor(b.minZ), Mth.floor(b.maxX), Mth.floor(b.maxY), Mth.floor(b.maxZ))) {
                Cell c = at.get(p);
                if (c != null && c.changed && !c.was.getCollisionShape(level, p).isEmpty()) return false;
            }
            return true;
        }

        /** For the tests: how many are away, how many are not what they were. */
        @Override
        public String toString() {
            int away = 0;
            for (Cell c : cells) if (c.changed) away++;
            return "cells=" + cells.size() + " away=" + away + " things=" + things.size();
        }
    }

    private static boolean solid(ServerLevel level, Cell c) {
        return c.was.isCollisionShapeFullBlock(level, c.pos);
    }

    /** Written down, nothing touched yet: the half sphere over the floor at 'middle', the floor itself, the wall round it. */
    static Site survey(ServerLevel level, Vec3 middle, double radius) {
        Site site = new Site(level);
        int floor = Mth.floor(middle.y + 0.01), reach = Mth.ceil(radius + OUT) + 1;
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        int cx = Mth.floor(middle.x), cz = Mth.floor(middle.z);
        for (int x = cx - reach; x <= cx + reach; x++) for (int z = cz - reach; z <= cz + reach; z++) for (int y = floor - 1; y <= floor + reach; y++) {
            if (level.isOutsideBuildHeight(y)) continue;
            double dx = x + 0.5 - middle.x, dz = z + 0.5 - middle.z, dy = y + 0.5 - middle.y;
            boolean ground = y == floor - 1;
            double far = ground ? Math.sqrt(dx * dx + dz * dz) : Math.sqrt(dx * dx + dy * dy + dz * dz);
            if (far >= radius + OUT) continue;
            p.set(x, y, z);
            BlockState was = level.getBlockState(p);
            int kind = ground ? FLOOR : far >= radius + IN ? SHELL : CLEARED;
            if (kind == CLEARED && was.isAir()) continue;
            BlockEntity b = was.hasBlockEntity() ? level.getBlockEntity(p) : null;
            BlockPos at = p.immutable();
            // (the wall only when it is whole)
            Cell c = new Cell(at, was, b == null ? null : b.saveWithFullMetadata(), kind, kind == SHELL ? 1e6 + far : far);
            site.cells.add(c);
            site.at.put(at, c);
        }
        site.cells.sort(Comparator.comparingDouble(c -> c.far));
        for (Entity e : level.getEntitiesOfClass(Entity.class, new AABB(middle, middle).inflate(radius + 1), VoidBlocks::thing)) {
            if (e.position().distanceTo(middle) > radius + 0.8 || e.getY() < floor - 1) continue;
            CompoundTag t = new CompoundTag();
            if (!e.save(t)) continue;
            site.things.add(t);
            e.discard();
        }
        Book book = Book.of(level);
        book.sites.add(site);
        book.setDirty();
        level.getDataStorage().save();
        return site;
    }

    private static boolean thing(Entity e) {
        return e instanceof HangingEntity || e instanceof ArmorStand || e instanceof EndCrystal || (e instanceof Boat || e instanceof AbstractMinecart) && !e.isVehicle();
    }

    private static void spawn(ServerLevel level, CompoundTag tag) {
        Entity e = EntityType.loadEntityRecursive(tag, level, x -> x);
        if (e != null) level.addFreshEntityWithPassengers(e);
    }

    /** The world was closed badly: what the file still holds goes back, where the domain's own blocks (or nothing) stand. */
    static void recover(ServerLevel level) {
        Book book = Book.of(level);
        if (book.sites.isEmpty()) return;
        int n = 0;
        for (Site s : book.sites) {
            for (Cell c : s.cells) {
                BlockState is = level.getBlockState(c.pos);
                if (is == c.was || is != c.now && !is.isAir() || c.kind == FLOOR && solid(level, c)) continue;
                put(level, c.pos, c.was, c.tag);
                n++;
            }
            for (CompoundTag t : s.things) if (!t.hasUUID("UUID") || level.getEntity(t.getUUID("UUID")) == null) spawn(level, t);
        }
        book.sites.clear();
        book.setDirty();
        BGBlades.LOGGER.info("[bgblades] {} blocks of a domain put back", n);
    }

    /** One block, and nobody hears of it but the light, the heights and the players. */
    private static void put(ServerLevel level, BlockPos pos, BlockState state, CompoundTag tag) {
        LevelChunk chunk = level.getChunkAt(pos);
        LevelChunkSection part = chunk.getSection(chunk.getSectionIndex(pos.getY()));
        int x = pos.getX() & 15, y = pos.getY(), z = pos.getZ() & 15;
        boolean empty = part.hasOnlyAir();
        chunk.removeBlockEntity(pos);
        BlockState old = part.setBlockState(x, y & 15, z, state);
        if (old != state) {
            for (Heightmap.Types type : new Heightmap.Types[]{Heightmap.Types.MOTION_BLOCKING, Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, Heightmap.Types.OCEAN_FLOOR, Heightmap.Types.WORLD_SURFACE})
                chunk.getOrCreateHeightmapUnprimed(type).update(x, y, z, state);
            var light = level.getChunkSource().getLightEngine();
            if (empty != part.hasOnlyAir()) light.updateSectionStatus(pos, part.hasOnlyAir());
            if (LightEngine.hasDifferentLightProperties(chunk, pos, old, state)) {
                chunk.getSkyLightSources().update(chunk, x, y, z);
                light.checkBlock(pos);
            }
        }
        if (tag != null) {
            BlockEntity b = BlockEntity.loadStatic(pos, state, tag);
            if (b != null) level.setBlockEntity(b);
        }
        chunk.setUnsaved(true);
        level.getChunkSource().blockChanged(pos);
    }

    /** What is written down in the world's file. */
    static final class Book extends SavedData {
        final List<Site> sites = new ArrayList<>();

        static Book of(ServerLevel level) {
            return level.getDataStorage().computeIfAbsent(tag -> read(level, tag), Book::new, FILE);
        }

        private static Book read(ServerLevel level, CompoundTag tag) {
            Book book = new Book();
            HolderGetter<Block> blocks = level.holderLookup(Registries.BLOCK);
            for (Tag one : tag.getList("sites", Tag.TAG_COMPOUND)) {
                CompoundTag s = (CompoundTag) one;
                Site site = new Site(level);
                List<BlockState> states = new ArrayList<>();
                for (Tag b : s.getList("states", Tag.TAG_COMPOUND)) states.add(NbtUtils.readBlockState(blocks, (CompoundTag) b));
                long[] at = s.getLongArray("at");
                int[] what = s.getIntArray("what");
                byte[] kind = s.getByteArray("kind");
                CompoundTag tags = s.getCompound("tags");
                for (int i = 0; i < at.length; i++) {
                    String key = String.valueOf(i);
                    Cell c = new Cell(BlockPos.of(at[i]), states.get(what[i]), tags.contains(key) ? tags.getCompound(key) : null, kind[i], 0);
                    site.cells.add(c);
                    site.at.put(c.pos, c);
                }
                for (Tag t : s.getList("things", Tag.TAG_COMPOUND)) site.things.add((CompoundTag) t);
                book.sites.add(site);
            }
            return book;
        }

        @Override
        public CompoundTag save(CompoundTag tag) {
            ListTag all = new ListTag();
            for (Site site : sites) {
                CompoundTag s = new CompoundTag(), tags = new CompoundTag();
                Map<BlockState, Integer> known = new HashMap<>();
                ListTag states = new ListTag();
                int n = site.cells.size();
                long[] at = new long[n];
                int[] what = new int[n];
                byte[] kind = new byte[n];
                for (int i = 0; i < n; i++) {
                    Cell c = site.cells.get(i);
                    at[i] = c.pos.asLong();
                    kind[i] = (byte) c.kind;
                    what[i] = known.computeIfAbsent(c.was, w -> {
                        states.add(NbtUtils.writeBlockState(w));
                        return states.size() - 1;
                    });
                    if (c.tag != null) tags.put(String.valueOf(i), c.tag.copy());
                }
                s.put("states", states);
                s.putLongArray("at", at);
                s.putIntArray("what", what);
                s.putByteArray("kind", kind);
                s.put("tags", tags);
                ListTag things = new ListTag();
                for (CompoundTag t : site.things) things.add(t.copy());
                s.put("things", things);
                all.add(s);
            }
            tag.put("sites", all);
            return tag;
        }
    }
}
