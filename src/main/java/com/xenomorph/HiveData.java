package com.xenomorph;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/** Every hive that actually got built (position + leader caste id), so commands can find them. */
public class HiveData extends SavedData {
    public record Entry(BlockPos pos, String kind) {}
    public final List<Entry> hives = new ArrayList<>();
    public final java.util.Set<Long> tunneled = new java.util.HashSet<>();   // hive cores that already have their way to the surface
    public boolean isTunneled(BlockPos p) { return tunneled.contains(p.asLong()); }
    public void markTunneled(BlockPos p) { tunneled.add(p.asLong()); setDirty(); }

    /** What a hive has been through: directions already dug (bits), regrow passes lived, passes without a queen, and whether its last xeno fell. way = direction of the stair to daylight + 1 (0 not looked for yet, -1 none), leading from step `from` to step `to`; hunt = game time from which the next hunting party may leave. */
    public static final class Life { public int cells, age, orphan, way, from, to; public boolean silent, wide; public long hunt; }
    /** The one way in and out of a hive that its brood knows by heart: a straight stair, one block up per step. */
    public record Route(BlockPos core, int dx, int dz, int from, int to, boolean wide) {
        public double along(Vec3 p) { return (p.x - core.getX() - .5) * dx + (p.z - core.getZ() - .5) * dz; }
        public double aside(Vec3 p) { return Math.abs((p.x - core.getX() - .5) * dz) + Math.abs((p.z - core.getZ() - .5) * dx); }
        /** Middle of the way at step s; before `from` the floor of the throne, beyond `to` the ground outside. */
        public Vec3 at(double s) { return new Vec3(core.getX() + .5 + dx * s, core.getY() - 4 + Math.min(Math.max(s, from), to) - from, core.getZ() + .5 + dz * s); }
        /** On the stair itself, up to the last step under the maw. */
        public boolean holds(Vec3 p) { double s = along(p), y = p.y - at(s).y; return s > from - .7 && s < to + 2.5 && aside(p) < 3 && y > -2.5 && y < 6; }
        /** In the throne room or a side chamber. */
        public boolean inside(Vec3 p) { return !holds(p) && Math.abs(p.y - core.getY() + 2) < 7.5 && Math.abs(p.x - core.getX()) < 27 && Math.abs(p.z - core.getZ()) < 27; }
    }
    /** null if the hive has no stair. */
    public Route route(BlockPos core) { Life l = lives.get(core.asLong()); if (l == null || l.way <= 0) return null; int[] d = HiveDig.DIRS[l.way - 1]; return new Route(core, d[0], d[1], l.from, l.to, l.wide); }
    private final java.util.Map<Long, Life> lives = new java.util.HashMap<>();
    public Life life(BlockPos p) { setDirty(); return lives.computeIfAbsent(p.asLong(), k -> new Life()); }
    public boolean silent(BlockPos p) { Life l = lives.get(p.asLong()); return l != null && l.silent; }

    public static HiveData get(ServerLevel l) { return l.getDataStorage().computeIfAbsent(HiveData::load, HiveData::new, "xenomorph_hives"); }
    public void add(BlockPos p, String kind) { hives.add(new Entry(p, kind)); setDirty(); }

    public static HiveData load(CompoundTag t) {
        HiveData d = new HiveData();
        for (Tag e : t.getList("Hives", Tag.TAG_COMPOUND)) { CompoundTag c = (CompoundTag) e; d.hives.add(new Entry(new BlockPos(c.getInt("X"), c.getInt("Y"), c.getInt("Z")), c.getString("Kind"))); }
        for (Tag e : t.getList("Lives", Tag.TAG_COMPOUND)) { CompoundTag c = (CompoundTag) e; Life l = new Life(); l.cells = c.getInt("Cells"); l.age = c.getInt("Age"); l.orphan = c.getInt("Orphan"); l.silent = c.getBoolean("Silent"); l.way = c.getInt("Way"); l.from = c.getInt("From"); l.to = c.getInt("To"); l.wide = c.getBoolean("Wide"); l.hunt = c.getLong("Hunt"); d.lives.put(c.getLong("Pos"), l); }
        for (long l : t.getLongArray("TunneledV4")) d.tunneled.add(l);
        return d;
    }
    @Override public CompoundTag save(CompoundTag t) {
        ListTag l = new ListTag();
        for (Entry e : hives) { CompoundTag c = new CompoundTag(); c.putInt("X", e.pos.getX()); c.putInt("Y", e.pos.getY()); c.putInt("Z", e.pos.getZ()); c.putString("Kind", e.kind); l.add(c); }
        t.put("Hives", l);
        ListTag v = new ListTag();
        lives.forEach((k, e) -> { CompoundTag c = new CompoundTag(); c.putLong("Pos", k); c.putInt("Cells", e.cells); c.putInt("Age", e.age); c.putInt("Orphan", e.orphan); c.putBoolean("Silent", e.silent); c.putInt("Way", e.way); c.putInt("From", e.from); c.putInt("To", e.to); c.putBoolean("Wide", e.wide); c.putLong("Hunt", e.hunt); v.add(c); });
        t.put("Lives", v);
        t.putLongArray("TunneledV4", tunneled.stream().mapToLong(Long::longValue).toArray());
        return t;
    }
}
