package dev.wispsmp;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** Dragon Egg "Scaling": 21 attribute stats, 200 points, plus the One Shot / Armor Break one-use abilities. */
public final class Egg {
	private record Stat(String id, String label, String attr, double def, double min, double max, double step,
			double above, double below, int[] costs, Item icon) {
		boolean effect() {
			return costs != null;
		}
	}

	private static Stat a(String id, String label, String attr, double def, double min, double max, double step, double above, double below, Item icon) {
		return new Stat(id, label, attr, def, min, max, step, above, below, null, icon);
	}

	private static Stat e(String id, String label, int[] costs, Item icon) {
		return new Stat(id, label, id, 0, 0, costs.length, 1, 0, 0, costs, icon);
	}

	// decoded from the plugin's EggModule static init
	private static final Stat[] STATS = {
		a("scale", "Scale", "scale", 1.0, 0.0625, 16.0, 0.0625, -4, 60, Items.SPYGLASS),
		a("attack_speed", "Attack Speed", "attack_speed", 4.0, 0.0, 20.0, 0.1, 3, -10, Items.FEATHER),
		a("attack_range", "Attack Range", "entity_interaction_range", 3.0, 0.0, 64.0, 0.5, 15, -10, Items.BOW),
		a("gravity", "Gravity", "gravity", 0.08, -1.0, 1.0, 0.01, 0, 0, Items.ANVIL),
		a("fall_damage", "Fall Damage", "fall_damage_multiplier", 1.0, 0.0, 100.0, 0.1, -2, 30, Items.LEATHER_BOOTS),
		a("movement_speed", "Movement Speed", "movement_speed", 0.1, 0.0, 1.0, 0.01, 300, -400, Items.SUGAR),
		a("sneaking_speed", "Sneaking Speed", "sneaking_speed", 0.3, 0.0, 1.0, 0.01, 50, -50, Items.LEATHER_LEGGINGS),
		a("knockback_resistance", "Knockback Resistance", "knockback_resistance", 0.0, 0.0, 1.0, 0.01, 50, 0, Items.SHIELD),
		a("max_health", "Max Health", "max_health", 20.0, 1.0, 200.0, 1.0, 2, -3, Items.GOLDEN_APPLE),
		a("armor", "Armor", "armor", 0.0, 0.0, 30.0, 1.0, 5, 0, Items.IRON_CHESTPLATE),
		e("resistance", "Resistance", new int[] {25, 50, 75, 200, 350}, Items.IRON_INGOT),
		a("attack_damage", "Attack Damage", "attack_damage", 1.0, 0.0, 50.0, 0.5, 10, 0, Items.IRON_SWORD),
		a("armor_toughness", "Armor Toughness", "armor_toughness", 0.0, 0.0, 20.0, 1.0, 10, 0, Items.DIAMOND),
		a("jump_strength", "Jump Strength", "jump_strength", 0.42, 0.0, 2.0, 0.01, 150, -100, Items.RABBIT_FOOT),
		a("step_height", "Step Height", "step_height", 0.6, 0.0, 5.0, 0.1, 50, 0, Items.COBBLESTONE_STAIRS),
		a("safe_fall", "Safe Fall Distance", "safe_fall_distance", 3.0, 0.0, 100.0, 1.0, 2, -1, Items.SLIME_BALL),
		a("block_reach", "Block Reach", "block_interaction_range", 4.5, 0.0, 64.0, 0.5, 10, -5, Items.STICK),
		a("break_speed", "Block Break Speed", "block_break_speed", 1.0, 0.0, 10.0, 0.1, 20, -10, Items.IRON_PICKAXE),
		e("regeneration", "Regeneration", new int[] {40, 80}, Items.GHAST_TEAR),
		e("fire_resistance", "Fire Resistance", new int[] {20}, Items.MAGMA_CREAM),
		e("invisibility", "Permanent Invisibility", new int[] {0}, Items.FERMENTED_SPIDER_EYE),
	};

	private static final Map<UUID, String> applied = new HashMap<>();

	private Egg() {}

	private static double r4(double v) {
		return Math.round(v * 10000.0) / 10000.0;
	}

	// ------------------------------------------------------------------ values & points
	private static double value(UUID id, Stat s) {
		Map<String, Double> m = Data.d.egg.get(id.toString());
		Double v = m == null ? null : m.get(s.id);
		return v == null ? s.def : v;
	}

	private static void put(UUID id, Stat s, double v) {
		Map<String, Double> m = Data.d.egg.computeIfAbsent(id.toString(), k -> new HashMap<>());
		if (Math.abs(v - s.def) < 1e-9) m.remove(s.id);
		else m.put(s.id, r4(v));
		Data.markDirty();
	}

	private static int cost(Stat s, double value) {
		if (s.effect()) {
			int v = (int) Math.round(value);
			if (v <= 0) return 0;
			return s.costs[Math.min(v, s.costs.length) - 1];
		}
		double d = r4(value - s.def);
		if (d == 0) return 0;
		double rate = d > 0 ? s.above : s.below;
		int n = (int) Math.floor(Math.abs(d) * Math.abs(rate) + 1e-6);
		return rate >= 0 ? n : -Math.min(n, 50);
	}

	public static int used(UUID id) {
		int t = 0;
		for (Stat s : STATS) t += cost(s, value(id, s));
		return t;
	}

	private static int total() {
		return Cfg.i("egg.total-points", 200);
	}

	// ------------------------------------------------------------------ state
	public static int armed(UUID id) {
		return Data.d.armed.getOrDefault(id.toString(), 0);
	}

	public static boolean active(ServerPlayer p) {
		if (Restrictor.blockedKey(p, "wisp:egg")) return false;
		return !Cfg.b("egg.require-egg-in-inventory", true) || Ids.has(p, "egg");
	}

	private static String plain(double v) {
		return BigDecimal.valueOf(v).stripTrailingZeros().toPlainString();
	}

	/** Make the player's real attributes match their stats. Cheap when nothing changed. */
	public static void sync(ServerPlayer p, boolean force) {
		UUID id = p.getUUID();
		boolean on = active(p);
		StringBuilder sig = new StringBuilder(on ? "1" : "0").append(armed(id));
		boolean any = armed(id) != 0;
		for (Stat s : STATS) {
			double v = value(id, s);
			sig.append('|').append(v);
			if (Math.abs(v - s.def) > 1e-9) any = true;
		}
		String now = sig.toString();
		String before = applied.get(id);
		if (!force && now.equals(before)) return;
		if (before == null && !any && !on) {
			applied.put(id, now);
			return;
		}
		applied.put(id, now);
		for (Stat s : STATS) {
			double v = value(id, s);
			if (s.effect()) {
				int lvl = (int) Math.round(v);
				if (before != null) Fx.clearEffect(p, s.id);
				if (on && lvl > 0) Fx.effect(p, s.id, -1, lvl - 1);
			} else {
				String mod = "wisp:egg_" + s.id;
				Fx.cmd(p, "attribute @s minecraft:" + s.attr + " modifier remove " + mod);
				if (on && Math.abs(v - s.def) > 1e-9) {
					Fx.cmd(p, "attribute @s minecraft:" + s.attr + " modifier add " + mod + " " + plain(r4(v - s.def)) + " add_value");
				}
			}
		}
		Fx.cmd(p, "attribute @s minecraft:attack_damage modifier remove wisp:egg_one_shot");
		Fx.cmd(p, "attribute @s minecraft:max_health modifier remove wisp:egg_armed_hp");
		int ar = armed(id);
		if (on && ar != 0) {
			if (ar == 1) Fx.cmd(p, "attribute @s minecraft:attack_damage modifier add wisp:egg_one_shot 2000 add_value");
			double hp = value(id, STATS[8]);
			Fx.cmd(p, "attribute @s minecraft:max_health modifier add wisp:egg_armed_hp " + plain(1.0 - hp) + " add_value");
		}
	}

	public static void forget(ServerPlayer p) {
		applied.remove(p.getUUID());
	}

	public static void tick(long t) {
		if (t % 20 != 0) return;
		for (ServerPlayer p : Fx.players()) sync(p, false);
	}

	// ------------------------------------------------------------------ editing
	private static void adjust(ServerPlayer p, Stat s, int steps) {
		UUID id = p.getUUID();
		double cur = value(id, s);
		double nv = Math.max(s.min, Math.min(s.max, r4(cur + steps * s.step)));
		if (Math.abs(nv - cur) < 1e-9) return;
		int before = used(id);
		put(id, s, nv);
		if (used(id) > total() && used(id) > before) {
			put(id, s, cur);
			Fx.bar(p, "Not enough points for that.", ChatFormatting.RED);
			return;
		}
		sync(p, true);
	}

	private static void reset(ServerPlayer p, Stat s) {
		put(p.getUUID(), s, s.def);
		sync(p, true);
	}

	public static void resetAll(ServerPlayer p) {
		Data.d.egg.remove(p.getUUID().toString());
		Data.d.armed.remove(p.getUUID().toString());
		Data.markDirty();
		sync(p, true);
	}

	private static void arm(ServerPlayer p, int mode) {
		if (mode == 0) Data.d.armed.remove(p.getUUID().toString());
		else Data.d.armed.put(p.getUUID().toString(), mode);
		Data.markDirty();
		sync(p, true);
		if (mode == 1) Fx.say(p, "One Shot Attack armed: your next hit deals +2000 damage. Max health is half a heart until you use it.", ChatFormatting.DARK_PURPLE);
		if (mode == 2) Fx.say(p, "Armor Break armed: your next hit strips their armor. Max health is half a heart until you use it.", ChatFormatting.DARK_PURPLE);
		if (mode == 0) Fx.say(p, "Disarmed.", ChatFormatting.GRAY);
	}

	// ------------------------------------------------------------------ GUI
	private static int slotOf(int i) {
		return (i / 7) * 9 + (i % 7) + 1;
	}

	public static void open(ServerPlayer p) {
		if (!Ids.has(p, "egg") && Cfg.b("egg.require-egg-in-inventory", true)) {
			Fx.say(p, "You need the Dragon Egg to do that.", ChatFormatting.RED);
			return;
		}
		if (Restrictor.blockedKey(p, "wisp:egg")) {
			Fx.say(p, "The Egg is restricted for you.", ChatFormatting.RED);
			return;
		}
		Gui.Builder b = new Gui.Builder("Scaling", 6);
		for (int i = 0; i < STATS.length; i++) {
			final Stat s = STATS[i];
			b.set(slotOf(i), new ItemStack(s.icon), (pl, btn, type) -> {
				if (type == ClickType.THROW) reset(pl, s);
				else adjust(pl, s, (btn == 0 ? 1 : -1) * (type == ClickType.QUICK_MOVE ? 5 : 1));
				render(b, pl);
			});
		}
		b.set(45, new ItemStack(Items.NETHERITE_SWORD), (pl, btn, type) -> {
			arm(pl, armed(pl.getUUID()) == 1 ? 0 : 1);
			render(b, pl);
		});
		b.set(46, new ItemStack(Items.NETHERITE_CHESTPLATE), (pl, btn, type) -> {
			arm(pl, armed(pl.getUUID()) == 2 ? 0 : 2);
			render(b, pl);
		});
		b.set(53, new ItemStack(Items.BARRIER), (pl, btn, type) -> {
			resetAll(pl);
			render(b, pl);
		});
		render(b, p);
		b.open(p);
	}

	private static String fmt(double v) {
		return plain(r4(v));
	}

	private static void render(Gui.Builder b, ServerPlayer p) {
		UUID id = p.getUUID();
		for (int i = 0; i < STATS.length; i++) {
			Stat s = STATS[i];
			double v = value(id, s);
			ItemStack st;
			if (s.effect()) {
				st = Gui.icon(s.icon, s.label, ChatFormatting.LIGHT_PURPLE,
					"Level: " + (int) Math.round(v) + " / " + (int) s.max,
					"Cost now: " + cost(s, v),
					"Left-click +1, right-click -1", "Q = reset");
			} else {
				String c = s.above == 0 && s.below == 0 ? "free" : "up " + (s.above >= 0 ? "+" : "") + (int) s.above + "/unit, down " + (int) s.below + "/unit";
				st = Gui.icon(s.icon, s.label, ChatFormatting.LIGHT_PURPLE,
					"Value: " + fmt(v) + "  (default " + fmt(s.def) + ")",
					"Step: " + fmt(s.step) + "   Range: " + fmt(s.min) + " to " + fmt(s.max),
					"Costs: " + c,
					"Left-click +, right-click -, shift = x5", "Q = reset");
			}
			b.set(slotOf(i), st);
		}
		int ar = armed(id);
		b.set(45, Gui.icon(Items.NETHERITE_SWORD, "One Shot Attack" + (ar == 1 ? " (ARMED)" : ""), ChatFormatting.DARK_RED,
			"Your next hit deals +2000 damage.", "Max health is half a heart while armed.", "Click to toggle."));
		b.set(46, Gui.icon(Items.NETHERITE_CHESTPLATE, "Armor Break" + (ar == 2 ? " (ARMED)" : ""), ChatFormatting.GOLD,
			"Your next hit strips their armor.", "Max health is half a heart while armed.", "Click to toggle."));
		b.set(49, Gui.icon(Items.EXPERIENCE_BOTTLE, "Points: " + used(id) + " / " + total(), ChatFormatting.GREEN,
			"Raising most stats costs points.", "Lowering gives a few back (max 50 per stat).", "Scale and Fall Damage are the other way round."));
		b.set(53, Gui.icon(Items.BARRIER, "Reset everything", ChatFormatting.RED, "Click to reset all stats."));
	}

	// ------------------------------------------------------------------ combat
	public static boolean allowDamage(LivingEntity victim, DamageSource src) {
		if (src.getEntity() instanceof ServerPlayer a && src.getDirectEntity() == a && armed(a.getUUID()) == 1 && Trust.trusts(a, victim, "egg")) return false;
		return true;
	}

	public static void afterDamage(LivingEntity victim, DamageSource src) {
		if (!(src.getEntity() instanceof ServerPlayer a) || src.getDirectEntity() != a) return;
		int mode = armed(a.getUUID());
		if (mode == 0 || !active(a)) return;
		if (mode == 2) {
			if (Trust.trusts(a, victim, "egg")) return;
			for (EquipmentSlot es : new EquipmentSlot[] {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET}) {
				victim.setItemSlot(es, ItemStack.EMPTY);
			}
			Fx.particle((ServerLevel) victim.level(), victim.position().add(0, 1, 0), "minecraft:crit", 0.3, 0.5, 0.3, 0.1, 25);
			Fx.sound(victim, "minecraft:entity.item.break", 1f, 1f);
			Fx.sound(victim, "minecraft:item.shield.break", 1f, 1f);
			Fx.bar(a, "Armor Break used.", ChatFormatting.GRAY);
		} else {
			Fx.sound(victim, "minecraft:entity.ender_dragon.hurt", 1f, 1f);
			Fx.bar(a, "One Shot Attack used.", ChatFormatting.GRAY);
		}
		arm(a, 0);
	}

	public static List<String> unused() {
		return new ArrayList<>();
	}
}
