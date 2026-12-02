package dev.wispsmp;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Dilation (clock): a black ring grows, holds, shrinks. Everyone inside (but you) is slowed to a crawl. */
public final class Dilation {
	private static final class Active {
		UUID caster;
		ServerLevel level;
		Vec3 center;
		int t;
	}

	private static final List<Active> active = new ArrayList<>();

	private Dilation() {}

	public static boolean isCaster(Entity e) {
		for (Active a : active) if (a.caster.equals(e.getUUID())) return true;
		return false;
	}

	public static boolean onUse(ServerPlayer p) {
		if (isCaster(p)) return true;
		String key = "dilation:" + p.getUUID();
		long left = Data.left(key);
		if (left > 0) {
			Fx.bar(p, "Dilation is on cooldown: " + left + "s", ChatFormatting.AQUA);
			return true;
		}
		Active a = new Active();
		a.caster = p.getUUID();
		a.level = (ServerLevel) p.level();
		a.center = p.position();
		active.add(a);
		Fx.sound(a.level, a.center, "minecraft:block.beacon.activate", 1f, 1.5f);
		return true;
	}

	/** The caster takes no damage while it runs (only /kill gets through). */
	public static boolean allowDamage(LivingEntity e, DamageSource src) {
		if (!Cfg.b("dilation.caster-invincible", true) || !isCaster(e)) return true;
		return src.is(DamageTypes.GENERIC_KILL);
	}

	public static void tick() {
		if (active.isEmpty()) return;
		int radius = Cfg.i("dilation.radius", 5);
		int per = Math.max(1, Cfg.i("dilation.seconds-per-ring", 1)) * 20;
		int hold = Cfg.i("dilation.hold-seconds", 3) * 20;
		int grow = radius * per;
		int total = grow + hold + radius * per;
		List<Active> done = new ArrayList<>();
		for (Active a : active) {
			a.t++;
			ServerPlayer caster = Fx.player(a.caster);
			if (caster != null) Fx.effect(caster, "resistance", 1, 4);
			int r;
			if (a.t <= grow) r = 1 + (a.t - 1) / per;
			else if (a.t <= grow + hold) r = radius;
			else r = radius - 1 - (a.t - grow - hold - 1) / per;
			if (a.t > total || r < 1) {
				done.add(a);
				continue;
			}
			if (a.t % 4 == 0) ring(a, r);
			slow(a, caster, r);
		}
		for (Active a : done) {
			active.remove(a);
			Data.setCooldown("dilation:" + a.caster, Cfg.i("dilation.cooldown-seconds", 20));
			Fx.sound(a.level, a.center, "minecraft:block.beacon.deactivate", 1f, 1.5f);
		}
	}

	private static void ring(Active a, int r) {
		for (int k = 0; k < 24; k++) {
			double ang = k * Math.PI * 2 / 24;
			Vec3 p = a.center.add(Math.cos(ang) * r, 0.15, Math.sin(ang) * r);
			black(a.level, p);
			black(a.level, p.add(0, 1.0, 0));
		}
	}

	private static void black(ServerLevel l, Vec3 p) {
		String cmd = "particle minecraft:dust{color:[0.0,0.0,0.0],scale:1.4} " + Fx.num(p.x) + " " + Fx.num(p.y) + " " + Fx.num(p.z) + " 0 0 0 0 1 force";
		if (Fx.cmdAt(l, p, cmd) == 0) Fx.particle(l, p, "minecraft:squid_ink", 0, 0, 0, 0, 1);
	}

	private static void slow(Active a, ServerPlayer caster, int r) {
		AABB box = new AABB(a.center.x - r, a.center.y - r, a.center.z - r, a.center.x + r, a.center.y + r, a.center.z + r);
		for (LivingEntity e : a.level.getEntitiesOfClass(LivingEntity.class, box)) {
			if (e.getUUID().equals(a.caster) || e.position().distanceTo(a.center) > r) continue;
			if (caster != null && Trust.trusts(caster, e, "dilation")) continue;
			Fx.effect(e, "slowness", 1, 5);
			Fx.effect(e, "mining_fatigue", 1, 3);
			Fx.effect(e, "weakness", 1, 3);
		}
	}
}
