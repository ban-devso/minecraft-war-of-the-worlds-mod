package ru.ban.wotw.entity.ai;

import java.util.ArrayList;
import java.util.List;
import java.util.PriorityQueue;

import it.unimi.dsi.fastutil.longs.Long2DoubleOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2LongOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import ru.ban.wotw.config.WotwConfig;
import ru.ban.wotw.entity.tripod.TripodTerrain;

/**
 * Навигация шагающей машины по карте высот: A* по сетке клеток 4×4 блока.
 * Перепады до maxStepHeight перешагивает, мелководье проходит вброд,
 * глубокую воду, лаву, обрывы и незагруженные чанки обходит.
 */
public final class StrideNavigation {
    private static final int CELL = 4;
    private static final int MAX_RADIUS_CELLS = 32;
    private static final int MAX_EXPANDED = 3000;
    private static final int MAX_WADE_DEPTH = 6;
    private static final double SLOPE_COST = 0.7;
    private static final double WATER_COST = 1.5;
    private static final double WAYPOINT_REACHED = CELL * 0.75;
    private static final double SMOOTH_STEP = CELL * 0.5;
    /** Длина шага машины: перепад maxStepHeight допустим на таком расстоянии, не на клетку. */
    private static final double STRIDE_LENGTH = 9.0;
    private static final int MIN_CELL_RISE = 2;

    private final Level level;
    private final List<Vec3> path = new ArrayList<>();
    private int index;
    private double speedModifier = 1.0;
    private final Long2ObjectOpenHashMap<TripodTerrain.Surface> surfaces = new Long2ObjectOpenHashMap<>();

    public StrideNavigation(Level level) {
        this.level = level;
    }

    public boolean isDone() {
        return index >= path.size();
    }

    public void stop() {
        path.clear();
        index = 0;
    }

    public double speedModifier() {
        return speedModifier;
    }

    public Vec3 nextWaypoint() {
        return isDone() ? null : path.get(index);
    }

    public Vec3 finalWaypoint() {
        return path.isEmpty() ? null : path.get(path.size() - 1);
    }

    /** Строит путь; при недостижимой цели ведёт к ближайшей достижимой клетке. */
    public boolean moveTo(Vec3 from, Vec3 target, double speed) {
        stop();
        speedModifier = speed;
        surfaces.clear();
        List<Vec3> cells = findPath(from, target);
        surfaces.clear();
        if (cells.isEmpty()) {
            return false;
        }
        path.addAll(cells);
        return true;
    }

    public void tick(Vec3 position) {
        while (!isDone()) {
            Vec3 wp = path.get(index);
            double dx = wp.x - position.x;
            double dz = wp.z - position.z;
            if (dx * dx + dz * dz > WAYPOINT_REACHED * WAYPOINT_REACHED) {
                break;
            }
            index++;
        }
    }

    private List<Vec3> findPath(Vec3 from, Vec3 target) {
        int sx = Mth.floor(from.x / CELL);
        int sz = Mth.floor(from.z / CELL);
        int tx = Mth.clamp(Mth.floor(target.x / CELL), sx - MAX_RADIUS_CELLS, sx + MAX_RADIUS_CELLS);
        int tz = Mth.clamp(Mth.floor(target.z / CELL), sz - MAX_RADIUS_CELLS, sz + MAX_RADIUS_CELLS);
        long start = ChunkPos.asLong(sx, sz);
        long goal = ChunkPos.asLong(tx, tz);
        if (surface(sx, sz) == null) {
            return List.of();
        }

        Long2DoubleOpenHashMap cost = new Long2DoubleOpenHashMap();
        cost.defaultReturnValue(Double.MAX_VALUE);
        Long2LongOpenHashMap cameFrom = new Long2LongOpenHashMap();
        LongOpenHashSet closed = new LongOpenHashSet();
        PriorityQueue<Node> open = new PriorityQueue<>();
        cost.put(start, 0.0);
        open.add(new Node(start, heuristic(sx, sz, tx, tz)));

        long best = start;
        double bestHeuristic = heuristic(sx, sz, tx, tz);
        int expanded = 0;
        while (!open.isEmpty() && expanded < MAX_EXPANDED) {
            long current = open.poll().cell;
            if (!closed.add(current)) {
                continue;
            }
            expanded++;
            int cx = ChunkPos.getX(current);
            int cz = ChunkPos.getZ(current);
            double h = heuristic(cx, cz, tx, tz);
            if (h < bestHeuristic) {
                best = current;
                bestHeuristic = h;
            }
            if (current == goal) {
                break;
            }
            expandNeighbours(current, cx, cz, sx, sz, tx, tz, cost, cameFrom, closed, open);
        }
        return smooth(reconstruct(start, best, cameFrom), from);
    }

    private void expandNeighbours(long current, int cx, int cz, int sx, int sz, int tx, int tz,
                                  Long2DoubleOpenHashMap cost, Long2LongOpenHashMap cameFrom,
                                  LongOpenHashSet closed, PriorityQueue<Node> open) {
        TripodTerrain.Surface here = surface(cx, cz);
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                if (dx == 0 && dz == 0) {
                    continue;
                }
                int nx = cx + dx;
                int nz = cz + dz;
                long next = ChunkPos.asLong(nx, nz);
                if (closed.contains(next)
                        || Math.abs(nx - sx) > MAX_RADIUS_CELLS || Math.abs(nz - sz) > MAX_RADIUS_CELLS) {
                    continue;
                }
                TripodTerrain.Surface there = surface(nx, nz);
                if (!passable(there) || !canStep(here, there)) {
                    continue;
                }
                if (dx != 0 && dz != 0 && (!canStep(here, surface(nx, cz)) || !canStep(here, surface(cx, nz)))) {
                    continue;
                }
                double step = (dx != 0 && dz != 0 ? Math.sqrt(2.0) : 1.0) * CELL;
                double g = cost.get(current) + step
                        + Math.abs(there.ground() - here.ground()) * SLOPE_COST
                        + there.fluidDepth() * WATER_COST;
                if (g < cost.get(next)) {
                    cost.put(next, g);
                    cameFrom.put(next, current);
                    open.add(new Node(next, g + heuristic(nx, nz, tx, tz)));
                }
            }
        }
    }

    private List<Vec3> reconstruct(long start, long end, Long2LongOpenHashMap cameFrom) {
        List<Vec3> result = new ArrayList<>();
        long cell = end;
        while (cell != start) {
            result.add(0, center(cell));
            cell = cameFrom.get(cell);
        }
        return result;
    }

    /** Выбрасывает промежуточные точки, если прямой отрезок проходим. */
    private List<Vec3> smooth(List<Vec3> points, Vec3 from) {
        if (points.size() < 3) {
            return points;
        }
        List<Vec3> result = new ArrayList<>();
        Vec3 anchor = from;
        for (int i = 0; i < points.size() - 1; i++) {
            if (!straightPassable(anchor, points.get(i + 1))) {
                result.add(points.get(i));
                anchor = points.get(i);
            }
        }
        result.add(points.get(points.size() - 1));
        return result;
    }

    private boolean straightPassable(Vec3 a, Vec3 b) {
        double length = Math.sqrt(a.distanceToSqr(b.x, a.y, b.z));
        int samples = Math.max(1, (int) Math.ceil(length / SMOOTH_STEP));
        TripodTerrain.Surface previous = surfaceAt(a.x, a.z);
        for (int s = 1; s <= samples; s++) {
            double t = (double) s / samples;
            TripodTerrain.Surface current = surfaceAt(Mth.lerp(t, a.x, b.x), Mth.lerp(t, a.z, b.z));
            if (!passable(current) || !canStep(previous, current)) {
                return false;
            }
            previous = current;
        }
        return true;
    }

    private Vec3 center(long cell) {
        int cx = ChunkPos.getX(cell);
        int cz = ChunkPos.getZ(cell);
        TripodTerrain.Surface s = surface(cx, cz);
        return new Vec3(cx * CELL + CELL * 0.5, s != null ? s.ground() : 0, cz * CELL + CELL * 0.5);
    }

    private TripodTerrain.Surface surfaceAt(double x, double z) {
        return surface(Mth.floor(x / CELL), Mth.floor(z / CELL));
    }

    private TripodTerrain.Surface surface(int cx, int cz) {
        long key = ChunkPos.asLong(cx, cz);
        if (surfaces.containsKey(key)) {
            return surfaces.get(key);
        }
        TripodTerrain.Surface s = TripodTerrain.sample(level, cx * CELL + CELL * 0.5, cz * CELL + CELL * 0.5);
        surfaces.put(key, s);
        return s;
    }

    private static boolean passable(TripodTerrain.Surface s) {
        return s != null && !s.lava() && s.fluidDepth() <= MAX_WADE_DEPTH;
    }

    private static boolean canStep(TripodTerrain.Surface a, TripodTerrain.Surface b) {
        if (a == null || b == null) {
            return false;
        }
        double perCell = Math.max(MIN_CELL_RISE, WotwConfig.MAX_STEP_HEIGHT.get() * CELL / STRIDE_LENGTH);
        return Math.abs(a.ground() - b.ground()) <= perCell;
    }

    private static double heuristic(int x, int z, int tx, int tz) {
        return Math.sqrt((double) (x - tx) * (x - tx) + (double) (z - tz) * (z - tz)) * CELL;
    }

    private record Node(long cell, double priority) implements Comparable<Node> {
        @Override
        public int compareTo(Node other) {
            return Double.compare(priority, other.priority);
        }
    }
}
