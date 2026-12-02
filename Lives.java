package dev.wispsmp;

import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.levelgen.Heightmap;

/** Lives, hearts above heads, elimination, revival and the Eye of Revival. */
public final class Lives {
	private Lives() {}

	public static boolean enabled() {
		return Cfg.b("lives.enabled", true);
	}

	public static int max() {
		return Math.max(1, Cfg.i("lives.max-lives", 3));
	}

	public static Data.Lives get(ServerPlayer p) {
		Data.Lives l = Data.lives(p.getUUID());
		if (l.lives < 0) l.lives = max();
		l.name = Fx.name(p);
		return l;
	}

	// ------------------------------------------------------------------ setup / hearts
	public static void setup() {
		if (enabled() && Cfg.b("lives.simple-death-messages", true)) Fx.cmd("gamerule show_death_messages false");
		if (!Cfg.b("lives.nametag-hearts", true)) return;
		for (int n = 0; n <= max(); n++) {
			String team = "wisp_hearts_" + n;
			Fx.cmd("team add " + team);
			String hearts = n == 0 ? " \u2620" : " " + "\u2764".repeat(n);
			Fx.cmd("team modify " + team + " suffix {text:\"" + hearts + "\",color:\"red\"}");
		}
	}

	public static void hearts(ServerPlayer p) {
		if (!enabled() || !Cfg.b("lives.nametag-hearts", true)) return;
		Data.Lives l = get(p);
		int n = Math.max(0, Math.min(max(), l.lives));
		Fx.cmd("team join wisp_hearts_" + n + " " + Fx.name(p));
	}

	// ------------------------------------------------------------------ events
	public static void onJoin(ServerPlayer p) {
		if (!enabled()) return;
		Data.Lives l = get(p);
		if (l.eliminated && l.pendingTp) {
			restore(p, l);
		} else if (l.eliminated && !Cfg.b("lives.use-ban-system", false)) {
			Fx.cmd(p, "gamemode spectator @s");
		}
		hearts(p);
	}

	public static void onRespawn(ServerPlayer p) {
		if (!enabled()) return;
		Data.Lives l = get(p);
		if (l.eliminated && !Cfg.b("lives.use-ban-system", false)) Fx.cmd(p, "gamemode spectator @s");
		hearts(p);
	}

	public static void onDeath(ServerPlayer p, DamageSource src) {
		if (!enabled()) return;
		Data.Lives l = get(p);
		if (l.eliminated) return;
		boolean byPlayer = src.getEntity() instanceof ServerPlayer && src.getEntity() != p;
		if (l.heartlock || (Cfg.b("lives.pvp-only-deaths", false) && !byPlayer)) {
			announce(p, "has died", false);
			return;
		}
		l.lives--;
		Data.markDirty();
		if (l.lives <= 0) {
			l.lives = 0;
			eliminate(p, l);
			announce(p, "has died", true);
		} else {
			announce(p, "has lost a life", true);
			hearts(p);
		}
	}

	private static void announce(ServerPlayer p, String text, boolean custom) {
		if (!Cfg.b("lives.simple-death-messages", true)) return;
		String hex = Cfg.s("lives.death-message-color", "#D12C2C").replace("#", "");
		int rgb;
		try {
			rgb = Integer.parseInt(hex, 16);
		} catch (NumberFormatException e) {
			rgb = 0xD12C2C;
		}
		Fx.broadcast(Fx.name(p) + " " + text, rgb);
	}

	private static void eliminate(ServerPlayer p, Data.Lives l) {
		l.eliminated = true;
		Data.markDirty();
		Fx.cmd("team join wisp_hearts_0 " + Fx.name(p));
		if (Cfg.b("lives.use-ban-system", false)) {
			l.deathBanned = true;
			String reason = Cfg.s("lives.ban-message", "You have run out of lives!").replace('&', '\u00a7');
			Fx.cmd("ban " + Fx.name(p) + " " + reason);
		} else {
			Fx.say(p, "You have run out of lives! You are now a spectator until someone revives you.", ChatFormatting.RED);
		}
	}

	// ------------------------------------------------------------------ queries
	public static List<Data.Lives> eliminated() {
		List<Data.Lives> out = new ArrayList<>();
		for (Data.Lives l : Data.d.lives.values()) if (l.eliminated) out.add(l);
		return out;
	}

	public static String uuidByName(String name) {
		for (Map.Entry<String, Data.Lives> en : Data.d.lives.entrySet()) {
			if (en.getValue().name.equalsIgnoreCase(name)) return en.getKey();
		}
		return null;
	}

	// ------------------------------------------------------------------ revival
	private static int rollLives() {
		JsonObject w = Cfg.obj("lives.revive-lives");
		int total = 0;
		for (String k : w.keySet()) total += w.get(k).getAsInt();
		if (total <= 0) return 1;
		int r = Fx.RNG.nextInt(total);
		for (String k : w.keySet()) {
			r -= w.get(k).getAsInt();
			if (r < 0) return Math.min(max(), Integer.parseInt(k));
		}
		return 1;
	}

	/** Revive by name (online or offline). Returns false if they weren't eliminated. */
	public static boolean revive(String name) {
		String uid = uuidByName(name);
		if (uid == null) return false;
		Data.Lives l = Data.d.lives.get(uid);
		if (!l.eliminated) return false;
		if (l.deathBanned) {
			Fx.cmd("pardon " + l.name);
			l.deathBanned = false;
		}
		l.lives = rollLives();
		l.eliminated = false;
		l.pendingTp = true;
		Data.markDirty();
		ServerPlayer p = Fx.player(UUID.fromString(uid));
		if (p != null) restore(p, l);
		Fx.broadcast(l.name + " has been revived!", ChatFormatting.GREEN);
		return true;
	}

	private static void restore(ServerPlayer p, Data.Lives l) {
		l.pendingTp = false;
		l.eliminated = false;
		Data.markDirty();
		Fx.cmd(p, "gamemode survival @s");
		String w = Cfg.s("lives.revive-spawn.world", "");
		ServerLevel lvl = w.isEmpty() ? Fx.overworld() : Fx.levelOr(w);
		double x = Cfg.d("lives.revive-spawn.x", 0), z = Cfg.d("lives.revive-spawn.z", 0);
		int h = lvl.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, (int) x, (int) z);
		double y = Math.max(Cfg.d("lives.revive-spawn.y", 64), h);
		Fx.tp(p, Fx.dimId(lvl), x, y, z);
		Fx.effect(p, "slow_falling", 20, 0);
		Fx.effect(p, "resistance", 20, 4);
		hearts(p);
		Fx.say(p, "You have been revived with " + l.lives + " " + (l.lives == 1 ? "life" : "lives") + ".", ChatFormatting.GREEN);
	}

	public static boolean reviveRandom() {
		List<Data.Lives> dead = eliminated();
		if (dead.isEmpty()) return false;
		return revive(dead.get(Fx.RNG.nextInt(dead.size())).name);
	}

	public static void setLives(String name, int amount) {
		String uid = uuidByName(name);
		if (uid == null) return;
		Data.Lives l = Data.d.lives.get(uid);
		l.lives = Math.max(0, Math.min(max(), amount));
		if (l.lives > 0 && l.eliminated) revive(name);
		Data.markDirty();
		ServerPlayer p = Fx.player(UUID.fromString(uid));
		if (p != null) hearts(p);
	}

	// ------------------------------------------------------------------ Eye of Revival
	public static boolean onEyeUse(ServerPlayer p, InteractionHand hand) {
		ItemStack st = p.getItemInHand(hand);
		int revives = Math.max(1, Ids.intTag(st, "revives", 1));
		if (eliminated().isEmpty()) {
			Fx.bar(p, "Nobody is eliminated.", ChatFormatting.GRAY);
			return true;
		}
		if (!p.isCreative()) st.shrink(1);
		Fx.sound(p, "minecraft:block.end_portal_frame.fill", 1f, 1f);
		int radius = Cfg.i("lives.eye-of-revival.pop-radius", 15);
		for (ServerPlayer o : ((ServerLevel) p.level()).players()) {
			if (o == p || o.distanceTo(p) <= radius) pop(o);
		}
		for (int i = 0; i < revives; i++) reviveRandom();
		return true;
	}

	private static void pop(ServerPlayer p) {
		for (InteractionHand h : InteractionHand.values()) {
			ItemStack s = p.getItemInHand(h);
			if (s.is(Items.TOTEM_OF_UNDYING)) {
				s.shrink(1);
				Fx.particle((ServerLevel) p.level(), p.position().add(0, 1, 0), "minecraft:totem_of_undying", 0.4, 0.6, 0.4, 0.4, 40);
				Fx.sound(p, "minecraft:item.totem.use", 1f, 1f);
				return;
			}
		}
	}
}
