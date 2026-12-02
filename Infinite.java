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

/** The Infinite: three endless grass layers reached with a One Way Ticket. */
public final class Infinite {
	private Infinite() {}

	public static String layerDim(int n) {
		return "wisp:infinite_" + n;
	}

	/** 1..3 if the player is in an Infinite layer, else 0. */
	public static int layerOf(ServerPlayer p) {
		String d = Fx.dimId(p);
		for (int i = 1; i <= 3; i++) if (d.equals(layerDim(i))) return i;
		return 0;
	}

	private static void drop(ServerPlayer p, String dim, double x, double z) {
		Fx.tp(p, dim, x, 250, z);
		p.fallDistance = 0;
		Fx.effect(p, "slow_falling", 30, 0);
		Fx.sound(p, "minecraft:block.portal.travel", 0.5f, 1.2f);
	}

	// ------------------------------------------------------------------ ticket
	public static boolean useTicket(ServerPlayer p, ItemStack st) {
		String d = Fx.dimId(p);
		if (d.equals("minecraft:the_nether") || d.equals("minecraft:the_end")) {
			Fx.bar(p, "The One Way Ticket doesn't work in the Nether or the End.", ChatFormatting.RED);
			return true;
		}
		if (layerOf(p) != 0) {
			Fx.bar(p, "You're already in the Infinite.", ChatFormatting.RED);
			return true;
		}
		String me = p.getUUID().toString();
		if (Data.d.ticketUsed.contains(me) && !Perm.admin(p)) {
			Fx.bar(p, "You've already used a One Way Ticket in the overworld.", ChatFormatting.RED);
			return true;
		}
		Data.d.ticketUsed.add(me);
		Data.markDirty();
		if (!p.isCreative()) st.shrink(1);
		enter(p);
		return true;
	}

	public static void enter(ServerPlayer p) {
		ServerLevel l = (ServerLevel) p.level();
		Fx.sound(l, p.position(), "minecraft:block.end_portal.spawn", 1f, 1f);
		Fx.particle(l, p.position().add(0, 1, 0), "minecraft:reverse_portal", 0.5, 1, 0.5, 0.1, 80);
		drop(p, layerDim(1), p.getX(), p.getZ());
		Fx.say(p, "An Infinite portal opens beneath you...", ChatFormatting.LIGHT_PURPLE);
	}

	// ------------------------------------------------------------------ portals
	private static void frame(ServerLevel l, BlockPos c) {
		Vec3 v = Vec3.atCenterOf(c);
		Fx.cmdAt(l, v, "fill " + (c.getX() - 1) + " " + (c.getY() - 1) + " " + (c.getZ() - 1) + " " + (c.getX() + 1) + " " + (c.getY() - 1) + " " + (c.getZ() + 1) + " minecraft:obsidian");
		int[][] ring = {{-1, 0}, {1, 0}, {0, -1}, {0, 1}, {-1, -1}, {-1, 1}, {1, -1}, {1, 1}};
		for (int[] r : ring) Fx.cmdAt(l, v, "setblock " + (c.getX() + r[0]) + " " + c.getY() + " " + (c.getZ() + r[1]) + " minecraft:end_portal_frame[eye=true]");
		Fx.cmdAt(l, v, "fill " + c.getX() + " " + c.getY() + " " + c.getZ() + " " + c.getX() + " " + (c.getY() + 2) + " " + c.getZ() + " minecraft:air");
	}

	private static void portal(ServerLevel l, BlockPos c, String destDim) {
		frame(l, c);
		Data.d.infinitePortals.add(new Data.Loc(Fx.dimId(l), c.getX(), c.getY(), c.getZ()));
		Data.d.infinitePortalDest.add(destDim);
		Data.markDirty();
	}

	private static void buildLayer(ServerPlayer p, int n) {
		Data.d.infiniteLayerBuilt.add(String.valueOf(n));
		ServerLevel l = (ServerLevel) p.level();
		BlockPos b = p.blockPosition();
		double yaw = Math.toRadians(p.getYRot());
		int dx = (int) Math.round(-Math.sin(yaw) * 8), dz = (int) Math.round(Math.cos(yaw) * 8);
		portal(l, b.offset(dx, 0, dz), n >= 3 ? "minecraft:overworld" : layerDim(n + 1));
		portal(l, b.offset(-dx, 0, -dz), n <= 1 ? "minecraft:overworld" : layerDim(n - 1));
	}

	public static void leave(ServerPlayer p) {
		if (layerOf(p) == 0) {
			Fx.say(p, "You're not in the Infinite.", ChatFormatting.RED);
			return;
		}
		BlockPos b = p.blockPosition().below();
		portal((ServerLevel) p.level(), b, "minecraft:overworld");
		Fx.say(p, "An exit portal opens beneath you. Step through to leave.", ChatFormatting.LIGHT_PURPLE);
	}

	public static boolean isDay(ServerLevel l) {
		return l.getDayTime() % 24000L < 12000L;
	}

	public static void tick(long t) {
		for (ServerPlayer p : Fx.players()) {
			int n = layerOf(p);
			if (n == 0) continue;
			if (t % 5 == 0 && p.onGround() && !Data.d.infiniteLayerBuilt.contains(String.valueOf(n))) buildLayer(p, n);
			if (n == 2 && p.onGround() && !p.isCreative() && !p.isSpectator() && isDay((ServerLevel) p.level())) {
				Fx.cmd(p, "damage @s 1 minecraft:out_of_world");
			}
		}
		if (t % 5 != 0 || Data.d.infinitePortals.isEmpty()) return;
		for (int i = 0; i < Data.d.infinitePortals.size(); i++) {
			Data.Loc c = Data.d.infinitePortals.get(i);
			ServerLevel l = Fx.level(c.dim);
			if (l == null) continue;
			Fx.particle(l, new Vec3(c.x + 0.5, c.y + 0.8, c.z + 0.5), "minecraft:reverse_portal", 0.4, 0.6, 0.4, 0.05, 6);
			for (ServerPlayer p : l.players()) {
				if (p.isSpectator() || Math.abs(p.getX() - (c.x + 0.5)) > 1.2 || Math.abs(p.getZ() - (c.z + 0.5)) > 1.2 || Math.abs(p.getY() - c.y) > 2) continue;
				String dest = Data.d.infinitePortalDest.get(i);
				drop(p, dest, p.getX(), p.getZ());
				if (dest.equals("minecraft:overworld")) Fx.say(p, "You left the Infinite.", ChatFormatting.LIGHT_PURPLE);
			}
		}
	}

	// ------------------------------------------------------------------ roster (the "King" menu)
	public static void roster(ServerPlayer viewer) {
		Gui.Builder b = new Gui.Builder("The Infinite", 3);
		int slot = 0;
		for (ServerPlayer o : Fx.players()) {
			int n = layerOf(o);
			if (n == 0 || slot >= 18) continue;
			b.set(slot++, Gui.icon(Items.PAPER, Fx.name(o), ChatFormatting.WHITE, "Layer " + n));
		}
		if (slot == 0) b.set(4, Gui.icon(Items.BARRIER, "The Infinite is empty", ChatFormatting.GRAY));
		b.set(22, Gui.icon(Items.ENDER_PEARL, "Leave the Infinite yourself", ChatFormatting.LIGHT_PURPLE, "Opens an exit portal beneath you."), (pl, btn, type) -> {
			pl.closeContainer();
			leave(pl);
		});
		b.open(viewer);
	}

	public static List<String> unused() {
		return new ArrayList<>();
	}
}
