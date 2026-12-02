package dev.wispsmp;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

/** Restrictor Pedestal (/restrictor ritual): load it and a countdown ends in a huge blast + a global restriction. */
public final class RPedestal {
	private RPedestal() {}

	private static boolean commandItem(ItemStack s) {
		return s.is(Items.COMMAND_BLOCK) || s.is(Items.CHAIN_COMMAND_BLOCK) || s.is(Items.REPEATING_COMMAND_BLOCK);
	}

	public static void summon(ServerPlayer p) {
		ServerLevel l = (ServerLevel) p.level();
		BlockPos b = p.blockPosition();
		String d = Fx.dimId(l);
		Fx.cmdAt(l, Vec3.atCenterOf(b), "fill " + (b.getX() - 1) + " " + b.getY() + " " + (b.getZ() - 1) + " " + (b.getX() + 1) + " " + b.getY() + " " + (b.getZ() + 1) + " minecraft:spruce_planks");
		Fx.cmdAt(l, Vec3.atCenterOf(b), "setblock " + b.getX() + " " + (b.getY() + 1) + " " + b.getZ() + " minecraft:spruce_planks");
		Fx.cmdAt(l, Vec3.atCenterOf(b), "setblock " + b.getX() + " " + (b.getY() + 2) + " " + b.getZ() + " minecraft:spruce_trapdoor[half=top,open=false]");
		Fx.cmdAt(l, Vec3.atCenterOf(b), "setblock " + b.getX() + " " + (b.getY() + 3) + " " + b.getZ() + " minecraft:gray_stained_glass_pane");
		Data.RPed rp = new Data.RPed();
		rp.loc = new Data.Loc(d, b.getX(), b.getY() + 1, b.getZ());
		rp.tag = "wisp_rped_" + System.nanoTime();
		Data.d.rpeds.add(rp);
		Data.markDirty();
		Fx.cmdAt(l, Vec3.atCenterOf(b), "summon minecraft:text_display " + Fx.num(b.getX() + 0.5) + " " + Fx.num(b.getY() + 3.2) + " " + Fx.num(b.getZ() + 0.5)
			+ " {Tags:[\"" + rp.tag + "\"],billboard:\"center\",text:{text:\"Restrictor Pedestal\",color:\"red\"}}");
		status(rp);
		Fx.say(p, "Restrictor Pedestal summoned. Right-click it with a loaded Restrictor and " + Cfg.i("pedestal.ritual-items", 5) + " command blocks.", ChatFormatting.RED);
	}

	private static Data.RPed nearest(ServerPlayer p, double max) {
		Data.RPed best = null;
		double bd = max * max;
		String d = Fx.dimId(p);
		for (Data.RPed r : Data.d.rpeds) {
			if (!r.loc.dim.equals(d)) continue;
			double dd = p.distanceToSqr(r.loc.x + 0.5, r.loc.y, r.loc.z + 0.5);
			if (dd < bd) {
				bd = dd;
				best = r;
			}
		}
		return best;
	}

	public static void remove(ServerPlayer p) {
		Data.RPed r = nearest(p, 10);
		if (r == null) {
			Fx.say(p, "No Restrictor Pedestal within 10 blocks.", ChatFormatting.RED);
			return;
		}
		tear(r);
		Data.d.rpeds.remove(r);
		Data.markDirty();
	}

	public static void explodeNearest(ServerPlayer p) {
		Data.RPed r = nearest(p, 10);
		if (r == null) {
			Fx.say(p, "No Restrictor Pedestal within 10 blocks.", ChatFormatting.RED);
			return;
		}
		explode(r);
	}

	private static void tear(Data.RPed r) {
		ServerLevel l = Fx.level(r.loc.dim);
		if (l == null) return;
		Vec3 c = new Vec3(r.loc.x + 0.5, r.loc.y, r.loc.z + 0.5);
		Fx.cmdAt(l, c, "fill " + (r.loc.x - 1) + " " + (r.loc.y - 1) + " " + (r.loc.z - 1) + " " + (r.loc.x + 1) + " " + (r.loc.y + 2) + " " + (r.loc.z + 1) + " minecraft:air replace #minecraft:planks");
		Fx.cmdAt(l, c, "setblock " + r.loc.x + " " + (r.loc.y + 1) + " " + r.loc.z + " minecraft:air");
		Fx.cmdAt(l, c, "setblock " + r.loc.x + " " + (r.loc.y + 2) + " " + r.loc.z + " minecraft:air");
		Fx.cmdAt(l, c, "kill @e[type=minecraft:text_display,tag=" + r.tag + "]");
	}

	private static boolean part(Data.RPed r, String dim, BlockPos pos) {
		return r.loc.dim.equals(dim) && Math.abs(pos.getX() - r.loc.x) <= 1 && Math.abs(pos.getZ() - r.loc.z) <= 1 && pos.getY() >= r.loc.y - 1 && pos.getY() <= r.loc.y + 3;
	}

	/** Right-click a block. Returns true if it was one of our pedestals. */
	public static boolean click(ServerPlayer p, BlockPos pos) {
		String d = Fx.dimId(p);
		for (Data.RPed r : Data.d.rpeds) {
			if (!part(r, d, pos)) continue;
			ItemStack held = p.getMainHandItem();
			int need = Cfg.i("pedestal.ritual-items", 5);
			if (r.armed) {
				Fx.bar(p, "The ritual is counting down: " + Restrictor.fmt(r.seconds), ChatFormatting.DARK_RED);
			} else if (Restrictor.isLoaded(held) && r.rid < 0) {
				r.rid = Ids.intTag(held, "rid", -1);
				p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, ItemStack.EMPTY);
				Fx.sound(p, "minecraft:block.respawn_anchor.charge", 1f, 1f);
				Fx.say(p, "Restrictor placed on the pedestal.", ChatFormatting.RED);
			} else if (commandItem(held) && r.items < need) {
				held.shrink(1);
				r.items++;
				Fx.sound(p, "minecraft:block.beacon.power_select", 1f, 1.4f);
				Fx.say(p, "Command items: " + r.items + "/" + need + (Cfg.b("pedestal.lock-command-items", true) ? " (they can't be taken back)." : "."), ChatFormatting.RED);
			} else {
				Fx.say(p, "Restrictor: " + (r.rid >= 0 ? "placed" : "missing") + ", command items " + r.items + "/" + need + ".", ChatFormatting.RED);
			}
			if (!r.armed && r.rid >= 0 && r.items >= need) {
				r.armed = true;
				r.total = Cfg.i("pedestal.countdown-seconds", 1200);
				r.seconds = r.total;
				Fx.broadcast("A Restrictor Pedestal has started its countdown!", ChatFormatting.DARK_RED);
			}
			Data.markDirty();
			status(r);
			return true;
		}
		return false;
	}

	/** Blocks of an armed pedestal can't be broken. */
	public static boolean protects(String dim, BlockPos pos) {
		for (Data.RPed r : Data.d.rpeds) if (part(r, dim, pos)) return true;
		return false;
	}

	private static void status(Data.RPed r) {
		ServerLevel l = Fx.level(r.loc.dim);
		if (l == null) return;
		int bars = Math.max(1, Cfg.i("pedestal.countdown-bars", 20));
		int left = r.armed && r.total > 0 ? (int) Math.ceil(bars * (double) r.seconds / r.total) : bars;
		StringBuilder full = new StringBuilder();
		StringBuilder gone = new StringBuilder();
		for (int i = 0; i < bars; i++) (i < left ? full : gone).append('|');
		String line2 = r.armed ? Restrictor.fmt(r.seconds) : "items " + r.items + "/" + Cfg.i("pedestal.ritual-items", 5) + (r.rid >= 0 ? " | loaded" : " | empty");
		Fx.cmdAt(l, new Vec3(r.loc.x + 0.5, r.loc.y, r.loc.z + 0.5), "data merge entity @e[type=minecraft:text_display,tag=" + r.tag + ",limit=1] {text:[{text:\"Restrictor Pedestal\\n\",color:\"red\"},{text:\""
			+ full + "\",color:\"dark_red\"},{text:\"" + gone + "\",color:\"dark_gray\"},{text:\"\\n" + Fx.esc(line2) + "\",color:\"white\"}]}");
	}

	public static void tick(long t) {
		if (t % 20 != 0 || Data.d.rpeds.isEmpty()) return;
		for (Data.RPed r : new ArrayList<>(Data.d.rpeds)) {
			if (!r.armed) continue;
			r.seconds--;
			ServerLevel l = Fx.level(r.loc.dim);
			if (l != null) Fx.sound(l, new Vec3(r.loc.x, r.loc.y, r.loc.z), "minecraft:block.note_block.bass", 1f, 0.6f);
			if (r.seconds <= 0) {
				explode(r);
			} else {
				status(r);
			}
			Data.markDirty();
		}
	}

	private static void explode(Data.RPed r) {
		ServerLevel l = Fx.level(r.loc.dim);
		Data.d.rpeds.remove(r);
		Data.markDirty();
		if (l == null) return;
		Vec3 c = new Vec3(r.loc.x + 0.5, r.loc.y + 1, r.loc.z + 0.5);
		Data.Restr src = Data.d.restr.get(String.valueOf(r.rid));
		int lethal = Cfg.i("pedestal.explosion.lethal-radius", 16);
		if (lethal > 0) {
			for (ServerPlayer pl : l.players()) {
				if (pl.position().distanceTo(c) <= lethal) Fx.cmd(pl, "damage @s 1000 minecraft:generic");
			}
		}
		if (Cfg.b("pedestal.explosion.cone.enabled", true)) cone(l, c);
		int power = Cfg.i("pedestal.explosion.power", 150);
		int radius = Math.max(1, Math.min(127, power / 2));
		tear(r);
		Fx.cmdAt(l, c, "summon minecraft:creeper " + Fx.num(c.x) + " " + Fx.num(c.y) + " " + Fx.num(c.z)
			+ " {powered:1b,ExplosionRadius:" + radius + "b,Fuse:0s,ignited:1b,NoAI:1b,Silent:1b,Invulnerable:1b}");
		if (src != null) {
			Data.d.globals.add(src.key + "|" + src.label);
			Fx.broadcast("A Restrictor Pedestal has gone off. " + src.label + " is now restricted for everyone.", ChatFormatting.DARK_RED);
		}
	}

	private static void cone(ServerLevel l, Vec3 c) {
		int rings = Math.max(2, Cfg.i("pedestal.explosion.cone.rings", 9));
		double h = Cfg.d("pedestal.explosion.cone.height", 4);
		double r0 = Cfg.d("pedestal.explosion.cone.bottom-radius", 0.3);
		double r1 = Cfg.d("pedestal.explosion.cone.top-radius", 1.5);
		for (int i = 0; i < rings; i++) {
			double f = i / (double) (rings - 1);
			double rad = r0 + (r1 - r0) * f;
			for (int k = 0; k < 16; k++) {
				double a = k * Math.PI * 2 / 16;
				Vec3 p = c.add(Math.cos(a) * rad, f * h, Math.sin(a) * rad);
				String cmd = "particle minecraft:dust{color:[1.0,0.0,0.0],scale:1.5} " + Fx.num(p.x) + " " + Fx.num(p.y) + " " + Fx.num(p.z) + " 0 0 0 0 1 force";
				if (Fx.cmdAt(l, p, cmd) == 0) Fx.particle(l, p, "minecraft:crimson_spore", 0, 0, 0, 0, 1);
			}
		}
	}

	public static List<String> unused() {
		return new ArrayList<>();
	}
}
