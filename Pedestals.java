package dev.wispsmp;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

/** Revival pedestals (the plugin's revival-pedestal.txt blueprint): right-click the beacon for an Eye of Revival. */
public final class Pedestals {
	private static final List<String[]> blueprint = new ArrayList<>();
	private static final List<Object[]> queue = new ArrayList<>();
	private static int spreadStage = 0;
	private static int spreadWait = 0;
	private static int spreadX, spreadZ;

	private Pedestals() {}

	public static void load() {
		try (BufferedReader r = new BufferedReader(new InputStreamReader(Pedestals.class.getResourceAsStream("/revival-pedestal.txt"), StandardCharsets.UTF_8))) {
			String line;
			while ((line = r.readLine()) != null) {
				line = line.trim();
				if (line.isEmpty()) continue;
				String[] p = line.split(" ", 4);
				if (p.length == 4) blueprint.add(p);
			}
		} catch (Exception e) {
			WispMod.LOG.error("Could not read revival-pedestal.txt", e);
		}
	}

	/** Build the blueprint with its lowest corner at origin. */
	public static void build(ServerLevel l, BlockPos o, boolean register) {
		Vec3 c = Vec3.atCenterOf(o);
		Fx.cmdAt(l, c, "fill " + o.getX() + " " + (o.getY() + 1) + " " + o.getZ() + " " + (o.getX() + 8) + " " + (o.getY() + 9) + " " + (o.getZ() + 8) + " minecraft:air");
		for (String[] b : blueprint) {
			int x = o.getX() + Integer.parseInt(b[0]);
			int y = o.getY() + Integer.parseInt(b[1]);
			int z = o.getZ() + Integer.parseInt(b[2]);
			Fx.cmdAt(l, c, "setblock " + x + " " + y + " " + z + " " + b[3]);
		}
		if (register) {
			Data.Pedestal p = new Data.Pedestal();
			p.loc = new Data.Loc(Fx.dimId(l), o.getX(), o.getY(), o.getZ());
			Data.d.pedestals.add(p);
			Data.markDirty();
		}
	}

	public static void summon(ServerPlayer p) {
		BlockPos b = p.blockPosition();
		build((ServerLevel) p.level(), new BlockPos(b.getX() - 4, b.getY() - 1, b.getZ() - 4), true);
		Fx.say(p, "Revival pedestal summoned.", ChatFormatting.LIGHT_PURPLE);
	}

	public static void remove(ServerPlayer p) {
		String d = Fx.dimId(p);
		Data.Pedestal best = null;
		double bd = 14 * 14;
		for (Data.Pedestal ped : Data.d.pedestals) {
			if (!ped.loc.dim.equals(d)) continue;
			double dd = p.distanceToSqr(ped.loc.x + 4.5, ped.loc.y + 2, ped.loc.z + 4.5);
			if (dd < bd) {
				bd = dd;
				best = ped;
			}
		}
		if (best == null) {
			Fx.say(p, "No revival pedestal within 14 blocks.", ChatFormatting.RED);
			return;
		}
		ServerLevel l = (ServerLevel) p.level();
		Fx.cmdAt(l, p.position(), "fill " + best.loc.x + " " + best.loc.y + " " + best.loc.z + " " + (best.loc.x + 8) + " " + (best.loc.y + 9) + " " + (best.loc.z + 8) + " minecraft:air");
		Data.d.pedestals.remove(best);
		Data.markDirty();
		Fx.say(p, "Pedestal removed.", ChatFormatting.GREEN);
	}

	private static Data.Pedestal containing(String dim, BlockPos pos) {
		for (Data.Pedestal p : Data.d.pedestals) {
			if (p.loc.dim.equals(dim) && pos.getX() >= p.loc.x && pos.getX() <= p.loc.x + 8 && pos.getZ() >= p.loc.z && pos.getZ() <= p.loc.z + 8
				&& pos.getY() >= p.loc.y && pos.getY() <= p.loc.y + 9) return p;
		}
		return null;
	}

	public static boolean protects(String dim, BlockPos pos) {
		return containing(dim, pos) != null;
	}

	/** Right-click a block: if it's a pedestal beacon, hand out an Eye of Revival. */
	public static boolean click(ServerPlayer p, BlockPos pos) {
		ServerLevel l = (ServerLevel) p.level();
		Data.Pedestal ped = containing(Fx.dimId(l), pos);
		if (ped == null || !l.getBlockState(pos).is(Blocks.BEACON)) return false;
		String me = p.getUUID().toString();
		if (Cfg.b("lives.pedestals.once-per-player", true) && ped.claimed.contains(me)) {
			Fx.bar(p, "You already took an Eye of Revival from this pedestal.", ChatFormatting.RED);
			return true;
		}
		ped.claimed.add(me);
		Data.markDirty();
		Ids.give(p, "eye");
		Fx.sound(p, "minecraft:block.beacon.activate", 1f, 1.5f);
		Fx.say(p, "You took an Eye of Revival.", ChatFormatting.LIGHT_PURPLE);
		return true;
	}

	// ------------------------------------------------------------------ natural spawning in new chunks
	public static void onNewChunk(ServerLevel l, int cx, int cz) {
		if (!Cfg.b("lives.pedestals.natural-spawning.enabled", true) || blueprint.isEmpty()) return;
		String d = Fx.dimId(l);
		String cat = d.equals("minecraft:overworld") ? "normal" : d.equals("minecraft:the_nether") ? "nether" : d.equals("minecraft:the_end") ? "the_end" : null;
		if (cat == null || !Cfg.b("lives.pedestals.natural-spawning.dimensions." + cat, true)) return;
		double min = Cfg.d("lives.pedestals.natural-spawning.min-distance", 750);
		double max = Cfg.d("lives.pedestals.natural-spawning.max-distance", 1500);
		double avg = (min + max) / 2;
		if (Fx.RNG.nextDouble() > 256.0 / (avg * avg)) return;
		int x = cx * 16 + 8, z = cz * 16 + 8;
		for (Data.Pedestal p : Data.d.pedestals) {
			if (!p.loc.dim.equals(d)) continue;
			double dx = p.loc.x - x, dz = p.loc.z - z;
			if (dx * dx + dz * dz < min * min) return;
		}
		queue.add(new Object[] {d, x, z});
	}

	private static BlockPos ground(ServerLevel l, int x, int z) {
		String d = Fx.dimId(l);
		if (d.equals("minecraft:the_nether")) {
			int top = Cfg.i("lives.pedestals.natural-spawning.nether-max-y", 100);
			for (int y = top; y > 32; y--) {
				BlockPos p = new BlockPos(x, y, z);
				if (!l.getBlockState(p.below()).isAir() && l.getBlockState(p.below()).getFluidState().isEmpty() && l.getBlockState(p).isAir() && l.getBlockState(p.above(4)).isAir()) return p;
			}
			return null;
		}
		int h = l.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
		if (h <= 5) return null;
		BlockPos p = new BlockPos(x, h, z);
		if (l.getBlockState(p.below()).isAir() || !l.getBlockState(p.below()).getFluidState().isEmpty()) return null;
		return p;
	}

	public static void tick(long t) {
		if (!queue.isEmpty() && t % 5 == 0) {
			Object[] q = queue.remove(0);
			ServerLevel l = Fx.level((String) q[0]);
			if (l != null) {
				BlockPos g = ground(l, (Integer) q[1], (Integer) q[2]);
				if (g != null) build(l, new BlockPos(g.getX() - 4, g.getY() - 1, g.getZ() - 4), true);
			}
		}
		if (!Cfg.b("lives.pedestals.spread.enabled", true) || t % 20 != 0) return;
		int count = Cfg.i("lives.pedestals.spread.count", 15);
		ServerLevel l = Fx.overworld();
		if (l == null) return;
		int have = 0;
		for (Data.Pedestal p : Data.d.pedestals) if (p.loc.dim.equals("minecraft:overworld")) have++;
		if (spreadStage == 0) {
			if (have >= count) return;
			int rad = Cfg.i("lives.pedestals.spread.radius", 6000);
			spreadX = Fx.RNG.nextInt(rad * 2) - rad;
			spreadZ = Fx.RNG.nextInt(rad * 2) - rad;
			Fx.cmd("execute in minecraft:overworld run forceload add " + spreadX + " " + spreadZ);
			spreadStage = 1;
			spreadWait = 3;
		} else if (--spreadWait <= 0) {
			BlockPos g = ground(l, spreadX, spreadZ);
			if (g != null) build(l, new BlockPos(g.getX() - 4, g.getY() - 1, g.getZ() - 4), true);
			Fx.cmd("execute in minecraft:overworld run forceload remove " + spreadX + " " + spreadZ);
			spreadStage = 0;
		}
	}
}
