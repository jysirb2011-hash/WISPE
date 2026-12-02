package dev.wispsmp;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** Book o' Knowledge (and the Second Gen book): summons, tools, origin/gateway, siphon, randomizer, Kynara, SCRAM. */
public final class Book {
	private static final Map<UUID, Integer> lastXp = new HashMap<>();
	private static final Map<UUID, Object[]> breaking = new HashMap<>(); // uuid -> {dim, BlockPos, start ms}

	private Book() {}

	// ------------------------------------------------------------------ the books themselves
	private static String link(String text, String action, String color) {
		return "{text:\"" + text + "\\n\",color:\"" + color + "\",click_event:{action:\"run_command\",command:\"/wispbook " + action + "\"}}";
	}

	private static String head(String t) {
		return "{text:\"" + t + "\\n\\n\",color:\"dark_gray\",bold:true}";
	}

	private static String info(String t) {
		return "{text:\"" + t + "\\n\\n\",color:\"black\"}";
	}

	private static String page(String... parts) {
		return "[\"\"," + String.join(",", parts) + "]";
	}

	public static String spec(int gen) {
		String origin = page(head("  [ POINT OF ORIGIN ]"), info("Bind the book to your current location. You may change it whenever you want."), link("[ SET ORIGIN ]", "origin_set", "gray"), link("[ RETURN ]", "origin_return", "dark_green"));
		String gateway = page(head("     [ GATEWAY ]"), info("Set a gateway and travel back to it whenever you like."), link("[ SET GATEWAY ]", "gateway_set", "gray"), link("[ TRAVEL ]", "gateway_travel", "dark_purple"));
		List<String> pages = new ArrayList<>();
		String title;
		if (gen == 1) {
			title = "Book o' Knowledge";
			pages.add(page(head("      [ Mobs ]"), link("[ Piglin Brute ]", "piglinbrute", "gold"), link("[ Creeper ]", "creeper", "dark_green"), link("[ Elder Guardian ]", "elderguardian", "dark_aqua"),
				link("[ Enderman ]", "enderman", "dark_purple"), link("[ Warden ]", "warden", "dark_aqua"), link("[ Wither ]", "wither", "black"), link("[ Ravager ]", "ravager", "gray")));
			pages.add(page(head("      [ Items ]"), link("[ Fractured ]", "fractured", "red"), link("[ Lumber ]", "lumber", "light_purple"), link("[ Burrow ]", "burrow", "light_purple")));
			pages.add(origin);
			pages.add(gateway);
			pages.add(page(head("     [ Siphon ]"), info("Call every mob you summoned to your side, healed and strengthened."), link("[ Siphon ]", "siphon", "red")));
			pages.add(page(head("   [ Randomizer ]"), info("?? ?? ?? ??"), link("[ Randomizer ]", "randomizer", "white")));
			pages.add(page(head("     [ Kynara ]"), info("A huge blast around you."), link("[ Kynara ]", "kynara", "dark_red")));
		} else {
			title = "Second Gen Book o' Knowledge";
			pages.add(page(head("      [ Mobs ]"), link("[ Vindicator ]", "vindicator", "gray"), link("[ Breeze ]", "breeze", "aqua"), link("[ Nautilus ]", "nautilus", "dark_aqua"),
				link("[ Wither ]", "wither", "black"), link("[ Ravager ]", "ravager", "gray")));
			pages.add(page(head("    !!SCRAM!!"), info("Slow and darken everyone nearby."), link("[ SCRAM ]", "scram", "dark_red")));
			pages.add(origin);
			pages.add(gateway);
		}
		return "minecraft:written_book[written_book_content={title:\"" + Fx.esc(title) + "\",author:\"Server\",pages:[" + String.join(",", pages) + "]},max_stack_size=1,custom_data={wisp:\"book\",gen:" + gen + "}]";
	}

	public static void give(ServerPlayer p, int gen) {
		Ids.give(p, spec(gen), 1);
	}

	// ------------------------------------------------------------------ actions (/wispbook <action>)
	private static int gens(ServerPlayer p) {
		int g = 0;
		for (ItemStack s : new ItemStack[] {p.getMainHandItem(), p.getOffhandItem()}) {
			if (Ids.is(s, "book")) g |= Ids.intTag(s, "gen", 1) == 2 ? 2 : 1;
		}
		return g;
	}

	private static final Map<String, Integer> ONLY = new HashMap<>(); // 1 = first gen only, 2 = second gen only, 0 = both

	static {
		for (String k : new String[] {"creeper", "piglinbrute", "enderman", "elderguardian", "warden", "fractured", "lumber", "burrow", "siphon", "randomizer", "kynara"}) ONLY.put(k, 1);
		for (String k : new String[] {"vindicator", "breeze", "nautilus", "scram"}) ONLY.put(k, 2);
		for (String k : new String[] {"ravager", "wither", "origin_set", "origin_return", "gateway_set", "gateway_travel"}) ONLY.put(k, 0);
	}

	private static final Map<String, String> MOBS = new HashMap<>();

	static {
		MOBS.put("creeper", "creeper");
		MOBS.put("piglinbrute", "piglin_brute");
		MOBS.put("enderman", "enderman");
		MOBS.put("elderguardian", "elder_guardian");
		MOBS.put("ravager", "ravager");
		MOBS.put("wither", "wither");
		MOBS.put("warden", "warden");
		MOBS.put("vindicator", "vindicator");
		MOBS.put("breeze", "breeze");
		MOBS.put("nautilus", "nautilus");
	}

	public static void action(ServerPlayer p, String action) {
		Integer only = ONLY.get(action);
		if (only == null) return;
		int g = gens(p);
		if (g == 0) {
			Fx.say(p, "Hold a Book o' Knowledge (either hand) first.", ChatFormatting.RED);
			return;
		}
		if ((only == 1 && (g & 1) == 0) || (only == 2 && (g & 2) == 0)) {
			Fx.say(p, "That page isn't in the book you're holding.", ChatFormatting.RED);
			return;
		}
		int cost = Cfg.i("book.costs." + action, 0);
		if (cost > 0 && !p.isCreative()) {
			if (p.experienceLevel < cost) {
				Fx.say(p, "You need " + cost + " levels.", ChatFormatting.RED);
				return;
			}
		}
		boolean ok = switch (action) {
			case "fractured", "lumber", "burrow" -> {
				Ids.give(p, action);
				Fx.sound(p, "minecraft:entity.player.levelup", 1f, 1f);
				yield true;
			}
			case "origin_set" -> mark(p, Data.d.origin, "Point of origin");
			case "gateway_set" -> mark(p, Data.d.gateway, "Gateway");
			case "origin_return" -> travel(p, Data.d.origin, "Point of Origin");
			case "gateway_travel" -> travel(p, Data.d.gateway, "Gateway location");
			case "siphon" -> siphon(p);
			case "randomizer" -> randomizer(p);
			case "kynara" -> {
				kynara(p);
				yield true;
			}
			case "scram" -> scram(p);
			default -> summon(p, action);
		};
		if (ok && cost > 0 && !p.isCreative()) p.giveExperienceLevels(-cost);
	}

	// ------------------------------------------------------------------ summons
	public static String ownerTag(UUID id) {
		return "wisp_o_" + id;
	}

	private static boolean summon(ServerPlayer p, String action) {
		String mob = MOBS.get(action);
		if (mob == null) return false;
		String name = Character.toUpperCase(action.charAt(0)) + action.substring(1);
		Fx.cmd(p, "execute positioned ^ ^ ^3 run summon minecraft:" + mob + " ~ ~ ~ {Tags:[\"wisp_summon\",\"" + ownerTag(p.getUUID()) + "\"],PersistenceRequired:1b,CustomName:{text:\"" + name + "\"}}");
		Fx.sound(p, "minecraft:entity.evoker.cast_spell", 1f, 1f);
		return true;
	}

	public static boolean ownedBy(Entity e, UUID owner) {
		return e.getTags().contains(ownerTag(owner));
	}

	private static UUID ownerOf(Entity e) {
		for (String t : e.getTags()) {
			if (t.startsWith("wisp_o_")) {
				try {
					return UUID.fromString(t.substring(7));
				} catch (IllegalArgumentException ignored) {
				}
			}
		}
		return null;
	}

	private static boolean protectedPlayer(ServerPlayer p) {
		return Cfg.list("book.protected-players").contains(Fx.name(p));
	}

	/** A summoned mob never hurts its summoner (or protected players). Returns false to cancel the hit. */
	public static boolean allowDamage(LivingEntity victim, DamageSource src) {
		Entity a = src.getEntity();
		if (a == null || !a.getTags().contains("wisp_summon")) return true;
		UUID owner = ownerOf(a);
		if (owner != null && victim.getUUID().equals(owner)) return false;
		return !(victim instanceof ServerPlayer sp && protectedPlayer(sp));
	}

	private static List<Entity> summonsOf(UUID owner) {
		List<Entity> out = new ArrayList<>();
		String tag = ownerTag(owner);
		for (ServerLevel l : Fx.server.getAllLevels()) {
			for (Entity e : l.getAllEntities()) {
				if (e.getTags().contains(tag)) out.add(e);
			}
		}
		return out;
	}

	private static boolean siphon(ServerPlayer p) {
		List<Entity> mine = summonsOf(p.getUUID());
		if (mine.isEmpty()) {
			Fx.say(p, "You have no summoned mobs.", ChatFormatting.GRAY);
			return false;
		}
		for (Entity e : mine) {
			Fx.tp(e, (ServerLevel) p.level(), p.position());
			Fx.effect(e, "instant_health", 1, 4);
			Fx.effect(e, "absorption", 60, 4);
			Fx.effect(e, "resistance", 60, 1);
			Fx.effect(e, "strength", 60, 1);
			Fx.effect(e, "speed", 60, 1);
		}
		Fx.sound(p, "minecraft:entity.evoker.cast_spell", 1f, 1f);
		return true;
	}

	// ------------------------------------------------------------------ randomizer
	private static final Object[][] ROLLS = {
		{"speed", 0, 0}, {"strength", 0, 0}, {"haste", 0, 0}, {"resistance", 0, 0}, {"regeneration", 0, 0}, {"jump_boost", 0, 0}, {"fire_resistance", 0, 0},
		{"water_breathing", 0, 0}, {"night_vision", 0, 0}, {"absorption", 0, 0}, {"slow_falling", 0, 0}, {"luck", 0, 0}, {"dolphins_grace", 0, 0}, {"conduit_power", 0, 0},
		{"saturation", 5, 0}, {"speed", 30, 1}, {"strength", 30, 1}, {"haste", 30, 1}, {"resistance", 30, 1}, {"regeneration", 30, 1}, {"jump_boost", 30, 1},
		{"fire_resistance", 30, 0}, {"water_breathing", 30, 0}, {"night_vision", 30, 0}, {"absorption", 30, 1}, {"slow_falling", 30, 0}, {"luck", 30, 1},
		{"glowing", 30, 0}, {"invisibility", 30, 0}, {"speed", 20, 0}};

	private static boolean randomizer(ServerPlayer p) {
		Object[] r = ROLLS[Fx.RNG.nextInt(ROLLS.length)];
		int secs = (Integer) r[1];
		Fx.effect(p, (String) r[0], secs == 0 ? -1 : secs, (Integer) r[2]);
		Fx.sound(p, "minecraft:block.enchantment_table.use", 1f, 1f);
		Fx.say(p, "The Randomizer rolled: " + ((String) r[0]).replace('_', ' ') + (secs == 0 ? " (until you die or drink milk)" : " for " + secs + "s"), ChatFormatting.WHITE);
		return true;
	}

	// ------------------------------------------------------------------ origin / gateway
	private static boolean mark(ServerPlayer p, Map<String, Data.Loc> map, String label) {
		BlockPos b = p.blockPosition();
		map.put(p.getUUID().toString(), new Data.Loc(Fx.dimId(p), b.getX(), b.getY(), b.getZ()));
		Data.markDirty();
		Fx.sound(p, "minecraft:block.beacon.activate", 1f, 1f);
		Fx.say(p, label + " set to your current location.", ChatFormatting.GREEN);
		return false;
	}

	private static boolean travel(ServerPlayer p, Map<String, Data.Loc> map, String label) {
		Data.Loc l = map.get(p.getUUID().toString());
		if (l == null) {
			Fx.say(p, "No " + label + " has been set.", ChatFormatting.RED);
			return false;
		}
		Fx.tp(p, l.dim, l.x + 0.5, l.y, l.z + 0.5);
		Fx.sound(p, "minecraft:entity.enderman.teleport", 1f, 1f);
		Fx.particle((ServerLevel) p.level(), p.position().add(0, 1, 0), "minecraft:end_rod", 0.4, 0.6, 0.4, 0.1, 30);
		return false;
	}

	// ------------------------------------------------------------------ Kynara & SCRAM
	public static void kynara(ServerPlayer p) {
		ServerLevel l = (ServerLevel) p.level();
		Vec3 c = p.position();
		double R = Cfg.d("book.kynara.radius", 10);
		double max = Cfg.d("book.kynara.max-damage", 40), min = Cfg.d("book.kynara.min-damage", 8);
		Fx.sound(l, c, "minecraft:entity.wither.spawn", 2f, 1f);
		Fx.sound(l, c, "minecraft:entity.generic.explode", 2f, 0.8f);
		Fx.particle(l, c.add(0, 1, 0), "minecraft:explosion_emitter", 3, 2, 3, 0, 12);
		for (LivingEntity e : l.getEntitiesOfClass(LivingEntity.class, new AABB(c, c).inflate(R))) {
			if (e == p || ownedBy(e, p.getUUID()) || Trust.trusts(p, e, "book")) continue;
			if (e instanceof ServerPlayer sp && protectedPlayer(sp)) continue;
			double d = e.position().distanceTo(c);
			if (d > R) continue;
			double dmg = max - (max - min) * (d / R);
			Fx.cmd(e, "damage @s " + Fx.num(dmg) + " minecraft:player_explosion by " + Fx.name(p));
			if (e instanceof ServerPlayer sp && Cfg.b("book.kynara.damage-armor", true)) wearArmor(sp);
		}
		int r = (int) R;
		BlockPos o = p.blockPosition();
		for (int dx = -r; dx <= r; dx++) {
			for (int dy = -r; dy <= r; dy++) {
				for (int dz = -r; dz <= r; dz++) {
					if (dx * dx + dy * dy + dz * dz > r * r) continue;
					BlockPos pos = o.offset(dx, dy, dz);
					BlockState st = l.getBlockState(pos);
					if (st.isAir() || st.getDestroySpeed(l, pos) < 0) continue;
					String d = Fx.dimId(l);
					if (Pedestals.protects(d, pos) || RPedestal.protects(d, pos)) continue;
					l.setBlock(pos, Blocks.AIR.defaultBlockState(), 2);
				}
			}
		}
	}

	private static void wearArmor(ServerPlayer p) {
		int lo = Cfg.i("book.kynara.armor-damage-min", 350), hi = Cfg.i("book.kynara.armor-damage-max", 400);
		for (EquipmentSlot es : new EquipmentSlot[] {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET}) {
			ItemStack a = p.getItemBySlot(es);
			if (a.isEmpty() || !a.isDamageableItem()) continue;
			int dmg = a.getDamageValue() + lo + Fx.RNG.nextInt(Math.max(1, hi - lo + 1));
			if (dmg >= a.getMaxDamage()) {
				p.setItemSlot(es, ItemStack.EMPTY);
				Fx.sound(p, "minecraft:entity.item.break", 1f, 1f);
			} else {
				a.setDamageValue(dmg);
			}
		}
	}

	private static boolean solid(ServerLevel l, BlockPos pos) {
		return !l.getBlockState(pos).isAir();
	}

	private static boolean scram(ServerPlayer p) {
		ServerLevel l = (ServerLevel) p.level();
		double R = Cfg.d("book.scram.radius", 4.5);
		int secs = Cfg.i("book.scram.effect-seconds", 16);
		for (ServerPlayer o : l.players()) {
			if (o == p || o.distanceTo(p) > R || Trust.trusts(p, o, "book")) continue;
			Fx.effect(o, "slowness", secs, 0);
			Fx.effect(o, "darkness", secs, 0);
		}
		Fx.sound(p, "minecraft:entity.illusioner.cast_spell", 1f, 1f);
		Fx.particle(l, p.position().add(0, 1, 0), "minecraft:squid_ink", 2, 1, 2, 0.05, 80);
		BlockPos b = p.blockPosition();
		boolean roof = false;
		for (int y = 2; y <= 8; y++) if (solid(l, b.above(y))) roof = true;
		int walls = 0;
		BlockPos[] dirs = {b.offset(3, 1, 0), b.offset(-3, 1, 0), b.offset(0, 1, 3), b.offset(0, 1, -3)};
		for (BlockPos w : dirs) if (solid(l, w)) walls++;
		if (roof && walls >= 3) {
			Fx.say(p, "The enclosed space amplifies SCRAM...", ChatFormatting.DARK_RED);
			kynara(p);
		}
		return true;
	}

	// ------------------------------------------------------------------ tick: summons stay friendly, XP bonus, rings, Fractured
	public static void tick(long t) {
		double mult = Cfg.d("book.xp-multiplier", 2.0);
		for (ServerPlayer p : Fx.players()) {
			UUID id = p.getUUID();
			int now = p.totalExperience;
			Integer prev = lastXp.get(id);
			if (prev != null && now > prev && mult > 1.0 && gens(p) != 0) {
				int bonus = (int) Math.round((now - prev) * (mult - 1.0));
				if (bonus > 0) {
					p.giveExperiencePoints(bonus);
					now = p.totalExperience;
				}
			}
			lastXp.put(id, now);
		}
		if (t % 10 == 0) {
			for (ServerLevel l : Fx.server.getAllLevels()) {
				for (Entity e : l.getAllEntities()) {
					if (e instanceof Mob m && m.getTags().contains("wisp_summon") && m.getTarget() != null) {
						UUID owner = ownerOf(m);
						LivingEntity tg = m.getTarget();
						if ((owner != null && tg.getUUID().equals(owner)) || (tg instanceof ServerPlayer sp && protectedPlayer(sp))) m.setTarget(null);
					}
				}
			}
			rings();
		}
		if (t % 5 == 0) fractured();
	}

	private static void rings() {
		double view = Cfg.d("book.markers.view-distance", 48);
		double rad = Cfg.d("book.markers.radius", 0.8);
		for (ServerPlayer p : Fx.players()) {
			if (gens(p) == 0) continue;
			ring(p, Data.d.origin.get(p.getUUID().toString()), "minecraft:end_rod", view, rad);
			ring(p, Data.d.gateway.get(p.getUUID().toString()), "minecraft:soul_fire_flame", view, rad);
		}
	}

	private static void ring(ServerPlayer p, Data.Loc l, String particle, double view, double rad) {
		if (l == null || !l.dim.equals(Fx.dimId(p))) return;
		Vec3 c = new Vec3(l.x + 0.5, l.y + 0.1, l.z + 0.5);
		if (c.distanceTo(p.position()) > view) return;
		for (int k = 0; k < 12; k++) {
			double a = k * Math.PI * 2 / 12;
			Fx.particleFor(p, c.add(Math.cos(a) * rad, 0, Math.sin(a) * rad), particle, 0, 0, 0, 0, 1);
		}
	}

	// ------------------------------------------------------------------ Fractured: breaks command blocks after a long hold
	private static boolean commandBlock(BlockState s) {
		return s.is(Blocks.COMMAND_BLOCK) || s.is(Blocks.CHAIN_COMMAND_BLOCK) || s.is(Blocks.REPEATING_COMMAND_BLOCK);
	}

	public static void startBreak(ServerPlayer p, BlockPos pos) {
		if (!Ids.is(p.getMainHandItem(), "tool_fractured")) return;
		ServerLevel l = (ServerLevel) p.level();
		if (!commandBlock(l.getBlockState(pos))) return;
		breaking.put(p.getUUID(), new Object[] {Fx.dimId(l), pos, Fx.now()});
	}

	private static void fractured() {
		if (breaking.isEmpty()) return;
		long need = Cfg.i("ritual.fractured-break-seconds", 15) * 1000L;
		for (UUID id : new ArrayList<>(breaking.keySet())) {
			ServerPlayer p = Fx.player(id);
			Object[] b = breaking.get(id);
			if (p == null || !Ids.is(p.getMainHandItem(), "tool_fractured") || !Fx.dimId(p).equals(b[0])) {
				breaking.remove(id);
				continue;
			}
			BlockPos pos = (BlockPos) b[1];
			HitResult hr = p.pick(6.0, 0f, false);
			if (!(hr instanceof BlockHitResult bhr) || !bhr.getBlockPos().equals(pos)) {
				breaking.remove(id);
				continue;
			}
			long el = Fx.now() - (Long) b[2];
			if (el >= need) {
				breaking.remove(id);
				ServerLevel l = (ServerLevel) p.level();
				l.destroyBlock(pos, true);
				Data.d.ritualBlocks.removeIf(x -> x.same(Fx.dimId(l), pos.getX(), pos.getY(), pos.getZ()));
				Fx.sound(p, "minecraft:block.anvil.destroy", 1f, 1f);
			} else {
				Fx.bar(p, "Fractured: breaking... " + (int) ((el * 100) / need) + "%", ChatFormatting.RED);
			}
		}
	}
}
