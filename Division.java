package dev.wispsmp;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** Division (fishing rod): mark something (hit, shoot, right-click, wind charge) then cast to swap places. */
public final class Division {
	private static final Map<UUID, UUID> marks = new HashMap<>();

	private Division() {}

	private static boolean markable(Entity e) {
		return e instanceof LivingEntity || e.getType().toString().contains("wind_charge");
	}

	public static void mark(ServerPlayer p, Entity target) {
		if (!markable(target) || target == p) return;
		if (Trust.trusts(p, target, "division")) return;
		marks.put(p.getUUID(), target.getUUID());
		Fx.bar(p, "Division: marked " + target.getName().getString(), ChatFormatting.LIGHT_PURPLE);
		Fx.sound(p, "minecraft:block.amethyst_block.chime", 1f, 1.4f);
	}

	/** A projectile (arrow, wind charge...) from a player hit something: that marks it. */
	public static void onDamage(Entity victim, DamageSource src) {
		if (src.getEntity() instanceof ServerPlayer p && src.getDirectEntity() != p && Ids.has(p, "division")) {
			mark(p, victim);
		}
	}

	private static Entity marked(ServerPlayer p) {
		UUID id = marks.get(p.getUUID());
		if (id == null) return null;
		for (ServerLevel l : Fx.server.getAllLevels()) {
			Entity e = l.getEntity(id);
			if (e != null && e.isAlive()) return e;
		}
		marks.remove(p.getUUID());
		return null;
	}

	/** Right-click with the rod. Returns true if it swapped (so the cast is cancelled). */
	public static boolean onUse(ServerPlayer p) {
		if (p.fishing != null) return false; // reeling in
		Entity target = marked(p);
		if (target != null && target.level() != p.level()) {
			marks.remove(p.getUUID());
			target = null;
		}
		if (target == null) target = aimed(p, Cfg.d("division.cast-range", 20));
		if (target == null) return false;
		if (Trust.trusts(p, target, "division")) return false;
		swap(p, target);
		marks.remove(p.getUUID());
		return true;
	}

	public static void swap(ServerPlayer p, Entity target) {
		ServerLevel lvl = (ServerLevel) p.level();
		Vec3 a = p.position();
		Vec3 b = target.position();
		float ay = p.getYRot(), ap = p.getXRot();
		float by = target.getYRot(), bp = target.getXRot();
		Fx.tp(p, lvl, b, ay, ap);
		Fx.tp(target, lvl, a, by, bp);
		Fx.sound(lvl, a, "minecraft:block.iron_chain.place", 1f, 1f);
		Fx.sound(lvl, b, "minecraft:block.iron_chain.place", 1f, 1f);
		Fx.particle(lvl, a.add(0, 1, 0), "minecraft:witch", 0.3, 0.5, 0.3, 0.05, 12);
		Fx.particle(lvl, b.add(0, 1, 0), "minecraft:witch", 0.3, 0.5, 0.3, 0.05, 12);
		Fx.cmd(p, "kill @e[type=minecraft:fishing_bobber,distance=..6]");
	}

	public static LivingEntity aimed(ServerPlayer p, double range) {
		Vec3 eye = p.getEyePosition();
		Vec3 look = p.getViewVector(1.0F);
		Vec3 end = eye.add(look.scale(range));
		AABB box = p.getBoundingBox().expandTowards(look.scale(range)).inflate(1.0);
		LivingEntity best = null;
		double bd = range * range;
		for (Entity e : p.level().getEntities(p, box, x -> x instanceof LivingEntity && x.isAlive() && !x.isSpectator())) {
			AABB bb = e.getBoundingBox().inflate(e.getPickRadius() + 0.1);
			Optional<Vec3> hit = bb.clip(eye, end);
			if (hit.isPresent()) {
				double d = eye.distanceToSqr(hit.get());
				if (d < bd) {
					bd = d;
					best = (LivingEntity) e;
				}
			}
		}
		if (best != null) {
			BlockHitResult br = p.level().clip(new ClipContext(eye, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p));
			if (br.getType() != HitResult.Type.MISS && eye.distanceToSqr(br.getLocation()) < bd) return null;
		}
		return best;
	}
}
