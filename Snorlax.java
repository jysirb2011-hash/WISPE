package dev.wispsmp;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.AABB;

/** Snorlax snowball: freezes whatever it hits until it takes damage (or the safety timer runs out). */
public final class Snorlax {
	private static final Map<UUID, Long> pending = new HashMap<>(); // thrower -> tick of the throw
	private static final Map<UUID, Long> frozen = new HashMap<>(); // victim -> unfreeze tick
	private static long tickNo = 0;

	private Snorlax() {}

	/** The player is about to throw a Snorlax snowball: tag it a moment later. */
	public static void thrown(ServerPlayer p) {
		pending.put(p.getUUID(), tickNo);
	}

	public static void tick() {
		tickNo++;
		if (!pending.isEmpty()) {
			List<UUID> done = new ArrayList<>();
			for (Map.Entry<UUID, Long> en : pending.entrySet()) {
				ServerPlayer p = Fx.player(en.getKey());
				if (p == null) {
					done.add(en.getKey());
					continue;
				}
				if (tickNo - en.getValue() < 1) continue;
				AABB box = p.getBoundingBox().inflate(4);
				for (Entity e : p.level().getEntities(p, box, x -> x.getType().toString().contains("snowball") && x.tickCount <= 3)) {
					if (!e.getTags().contains("wisp_snorlax")) {
						e.addTag("wisp_snorlax");
						e.addTag("wisp_owner:" + p.getUUID());
					}
				}
				done.add(en.getKey());
			}
			for (UUID u : done) pending.remove(u);
		}
		if (frozen.isEmpty()) return;
		List<UUID> release = new ArrayList<>();
		for (Map.Entry<UUID, Long> en : frozen.entrySet()) {
			Entity e = find(en.getKey());
			if (e == null || !e.isAlive() || tickNo >= en.getValue()) {
				release.add(en.getKey());
				continue;
			}
			if (tickNo % 10 == 0) Fx.particle((ServerLevel) e.level(), e.position().add(0, 1, 0), "minecraft:snowflake", 0.3, 0.5, 0.3, 0.02, 4);
			if (e instanceof Mob m) m.setNoAi(true);
		}
		for (UUID u : release) unfreeze(u);
	}

	private static Entity find(UUID id) {
		for (ServerLevel l : Fx.server.getAllLevels()) {
			Entity e = l.getEntity(id);
			if (e != null) return e;
		}
		return null;
	}

	/** Called for every hit. Returns true if this hit froze the target. */
	public static void onDamage(LivingEntity victim, DamageSource src, float amount) {
		Entity direct = src.getDirectEntity();
		if (direct != null && direct.getTags().contains("wisp_snorlax")) {
			ServerPlayer owner = null;
			for (String t : direct.getTags()) {
				if (t.startsWith("wisp_owner:")) owner = Fx.player(UUID.fromString(t.substring(11)));
			}
			if (owner != null && Trust.trusts(owner, victim, "snorlax")) return;
			if (victim == owner) return;
			freeze(victim);
			return;
		}
		if (amount > 0 && frozen.containsKey(victim.getUUID())) unfreeze(victim.getUUID());
	}

	public static void freeze(LivingEntity e) {
		if (frozen.containsKey(e.getUUID())) return;
		long secs = Cfg.i("snorlax.freeze-seconds", 30);
		frozen.put(e.getUUID(), tickNo + secs * 20L);
		Fx.cmd(e, "attribute @s minecraft:movement_speed modifier add wisp:frozen -1 add_multiplied_total");
		Fx.cmd(e, "attribute @s minecraft:jump_strength modifier add wisp:frozen -1 add_value");
		if (e instanceof Mob m) m.setNoAi(true);
		Fx.sound(e, "minecraft:block.glass.place", 1f, 1f);
		Fx.sound(e, "minecraft:entity.player.hurt_freeze", 1f, 1f);
		if (e instanceof ServerPlayer p) Fx.say(p, "You've been frozen solid! Take damage to break free.", ChatFormatting.AQUA);
	}

	public static void unfreeze(UUID id) {
		frozen.remove(id);
		Entity e = find(id);
		if (e == null) return;
		Fx.cmd(e, "attribute @s minecraft:movement_speed modifier remove wisp:frozen");
		Fx.cmd(e, "attribute @s minecraft:jump_strength modifier remove wisp:frozen");
		if (e instanceof Mob m) m.setNoAi(false);
		Fx.sound(e, "minecraft:block.glass.break", 1f, 1f);
		if (e instanceof ServerPlayer p) Fx.say(p, "The ice shatters! You can move again.", ChatFormatting.AQUA);
	}

	public static void clearAll() {
		for (UUID u : new ArrayList<>(frozen.keySet())) unfreeze(u);
	}
}
