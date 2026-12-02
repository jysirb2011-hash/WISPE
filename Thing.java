package dev.wispsmp;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;

/** Thing 1 (blaze rod) and Thing 2 (amethyst shard): a link between two players. */
public final class Thing {
	private static final Map<UUID, Long> dying = new HashMap<>();
	private static long tickNo = 0;

	private Thing() {}

	private static boolean has(ServerPlayer p, String id) {
		return Cfg.b("thing.require-in-hand", false) ? Ids.holds(p, id) : Ids.has(p, id);
	}

	private static String mine(ServerPlayer p) {
		if (has(p, "thing1")) return "thing1";
		if (has(p, "thing2")) return "thing2";
		return null;
	}

	public static ServerPlayer partner(ServerPlayer p) {
		String m = mine(p);
		if (m == null) return null;
		String other = m.equals("thing1") ? "thing2" : "thing1";
		for (ServerPlayer o : Fx.players()) {
			if (o != p && o.isAlive() && !o.isSpectator() && has(o, other)) return o;
		}
		return null;
	}

	/** Right-click: teleport to your partner. */
	public static boolean onUse(ServerPlayer p, ItemStack st) {
		String key = "thing:" + p.getUUID();
		long left = Data.left(key);
		if (left > 0) {
			Fx.bar(p, "Thing is on cooldown: " + left + "s", ChatFormatting.RED);
			return true;
		}
		ServerPlayer q = partner(p);
		if (q == null) {
			Fx.bar(p, "Your partner isn't online.", ChatFormatting.RED);
			return true;
		}
		ServerLevel from = (ServerLevel) p.level();
		Fx.sound(from, p.position(), "minecraft:entity.enderman.teleport", 1f, 1f);
		Fx.particle(from, p.position().add(0, 1, 0), "minecraft:portal", 0.4, 0.6, 0.4, 0.3, 40);
		Fx.tp(p, (ServerLevel) q.level(), q.position(), q.getYRot(), q.getXRot());
		ServerLevel to = (ServerLevel) q.level();
		Fx.sound(to, q.position(), "minecraft:entity.enderman.teleport", 1f, 1f);
		Fx.particle(to, q.position().add(0, 1, 0), "minecraft:portal", 0.4, 0.6, 0.4, 0.3, 40);
		Data.setCooldown(key, Cfg.i("thing.teleport-cooldown-seconds", 10));
		return true;
	}

	/** Link-saves: a killing hit is survived while your partner is fine. Returns false to cancel the death. */
	public static boolean allowDeath(LivingEntity e, DamageSource src) {
		if (!(e instanceof ServerPlayer p) || !Cfg.b("thing.link-saves", true)) return true;
		if (mine(p) == null) return true;
		ServerPlayer q = partner(p);
		if (q == null || !q.isAlive()) return true;
		long window = Cfg.i("thing.double-death-window-ticks", 0);
		dying.put(p.getUUID(), tickNo);
		Long qt = dying.get(q.getUUID());
		if (qt != null && tickNo - qt <= window) {
			// both "die" together: the partner was saved a moment ago, now they really die too
			Fx.cmd(q, "kill @s");
			return true;
		}
		p.setHealth(2.0F);
		p.clearFire();
		Fx.effect(p, "regeneration", 45, 1);
		Fx.effect(p, "absorption", 60, 1);
		Fx.effect(p, "fire_resistance", 60, 0);
		Fx.sound(p, "minecraft:item.totem.use", 1f, 1f);
		Fx.particle((ServerLevel) p.level(), p.position().add(0, 1, 0), "minecraft:totem_of_undying", 0.4, 0.6, 0.4, 0.4, 30);
		Fx.say(p, "Your link saved you.", ChatFormatting.LIGHT_PURPLE);
		Fx.say(q, "Your link just saved your partner.", ChatFormatting.LIGHT_PURPLE);
		return false;
	}

	public static void tick() {
		tickNo++;
		if (tickNo % 5 != 0 || !Cfg.b("thing.link-effects", true)) return;
		for (ServerPlayer p : Fx.players()) {
			if (!has(p, "thing1")) continue;
			ServerPlayer q = partner(p);
			if (q != null) {
				copy(p, q);
				copy(q, p);
			}
		}
	}

	private static boolean shared(MobEffectInstance e) {
		return e.getDuration() > 40 && !e.isInfiniteDuration() && !(e.isAmbient() && !e.isVisible());
	}

	private static void copy(ServerPlayer a, ServerPlayer b) {
		for (MobEffectInstance ei : new ArrayList<>(a.getActiveEffects())) {
			if (!shared(ei)) continue;
			MobEffectInstance cur = b.getEffect(ei.getEffect());
			if (cur == null || cur.getAmplifier() < ei.getAmplifier()
				|| (cur.getAmplifier() == ei.getAmplifier() && cur.getDuration() + 20 < ei.getDuration())) {
				b.addEffect(new MobEffectInstance(ei));
			}
		}
	}
}
