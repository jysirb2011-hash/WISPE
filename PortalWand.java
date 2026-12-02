package dev.wispsmp;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

/** Portal Wand (breeze rod): opens a ring; step in to hop through the portal worlds, then back to a random spot. */
public final class PortalWand {
	private static final class Ring {
		ServerLevel level;
		Vec3 center;
		int ticks;
		String destDim;   // null = random exit
		double x, y, z;
		boolean ready;
	}

	private static final List<Ring> rings = new ArrayList<>();

	private PortalWand() {}

	private static String worldDim(String name) {
		return "wisp:" + name;
	}

	public static boolean onUse(ServerPlayer p) {
		String key = "wand:" + p.getUUID();
		if (Data.left(key) > 0) return true;
		List<String> worlds = Cfg.list("portalwand.worlds");
		int n = worlds.size();
		int[] st = Data.d.wand.getOrDefault(p.getUUID().toString(), new int[] {-1, 1});
		int pos = st[0], dir = st[1];
		String dest = null; // null = exit world
		if (pos == -1) {
			pos = 0;
			dir = 1;
			dest = worlds.get(0);
		} else if (dir == 1) {
			if (pos < n - 1) {
				pos++;
				dest = worlds.get(pos);
			} else {
				dir = -1;
				pos--;
				dest = worlds.get(pos);
			}
		} else if (pos > 0) {
			pos--;
			dest = worlds.get(pos);
		} else {
			pos = -1;
			dir = 1;
		}
		if (dest != null && Fx.level(worldDim(dest)) == null) {
			Fx.bar(p, "The portal worlds aren't installed (see the README).", ChatFormatting.RED);
			return true;
		}
		Data.d.wand.put(p.getUUID().toString(), new int[] {pos, dir});
		Data.markDirty();
		Data.setCooldown(key, Cfg.i("portalwand.cooldown-seconds", 2));
		Ring r = new Ring();
		r.level = (ServerLevel) p.level();
		Vec3 look = p.getLookAngle();
		r.center = new Vec3(p.getX() + look.x * 3, p.getY(), p.getZ() + look.z * 3);
		r.destDim = dest == null ? null : worldDim(dest);
		rings.add(r);
		Fx.sound(p, "minecraft:block.beacon.activate", 1f, 1.4f);
		Fx.sound(p, "minecraft:block.end_portal_frame.fill", 1f, 1f);
		return true;
	}

	private static void resolve(Ring r) {
		r.ready = true;
		if (r.destDim != null) {
			String world = r.destDim.substring(5);
			int[] s = PortalWorlds.spawn(world);
			r.x = s[0] + 0.5;
			r.y = s[1];
			r.z = s[2] + 0.5;
			return;
		}
		ServerLevel ow = Fx.overworld();
		int range = Cfg.i("portalwand.exit-range", 5000);
		for (int i = 0; i < 30; i++) {
			int x = Fx.RNG.nextInt(range * 2) - range, z = Fx.RNG.nextInt(range * 2) - range;
			int h = ow.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
			if (ow.getBlockState(new net.minecraft.core.BlockPos(x, h - 1, z)).getFluidState().isEmpty()) {
				r.x = x + 0.5;
				r.y = h;
				r.z = z + 0.5;
				return;
			}
		}
		r.x = 0.5;
		r.y = 100;
		r.z = 0.5;
	}

	public static void tick(long t) {
		double rad = Cfg.d("portalwand.portal-radius", 1.0);
		int life = Cfg.i("portalwand.portal-seconds", 15) * 20;
		for (Ring r : new ArrayList<>(rings)) {
			r.ticks++;
			if (r.ticks > life) {
				rings.remove(r);
				continue;
			}
			if (r.ticks % 2 == 0) {
				for (int k = 0; k < 16; k++) {
					double a = k * Math.PI * 2 / 16 + r.ticks * 0.1;
					Vec3 p = r.center.add(Math.cos(a) * rad, 0.1, Math.sin(a) * rad);
					Fx.particle(r.level, p, "minecraft:portal", 0, 0.2, 0, 0.0, 1);
				}
			}
			for (ServerPlayer p : r.level.players()) {
				if (p.isSpectator()) continue;
				double dx = p.getX() - r.center.x, dz = p.getZ() - r.center.z;
				if (dx * dx + dz * dz > (rad + 0.4) * (rad + 0.4) || Math.abs(p.getY() - r.center.y) > 3) continue;
				if (!r.ready) resolve(r);
				String dim = r.destDim == null ? "minecraft:overworld" : r.destDim;
				Fx.tp(p, dim, r.x, r.y, r.z);
				p.fallDistance = 0;
				Fx.sound(p, "minecraft:block.portal.travel", 0.6f, 1f);
			}
		}
	}
}
