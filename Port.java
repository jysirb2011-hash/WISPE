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
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;

/** Port (wither rose): banishes people to the void dimension. */
public final class Port {
	public static final String VOID = "wisp:void";

	private static final class Pending {
		UUID owner;
		String dim;
		BlockPos a, b;
		int ticks;
	}

	private static final List<Pending> pending = new ArrayList<>();

	private Port() {}

	public static boolean inVoid(ServerPlayer p) {
		return Fx.dimId(p).equals(VOID);
	}

	private static String msg(String key, String d) {
		return Cfg.s("port.messages." + key, d);
	}

	public static void give(ServerPlayer target) {
		Ids.give(target, Ids.portSpec(target.getUUID().toString()), 1);
	}

	// ------------------------------------------------------------------ banishing
	public static void send(ServerPlayer victim) {
		Fx.tp(victim, VOID, 0.5, 65, 0.5);
		Data.d.voided.add(victim.getUUID().toString());
		Data.markDirty();
		Fx.sound(victim, "minecraft:entity.enderman.teleport", 1f, 1f);
		Fx.say(victim, msg("banished", "You have been banished to the void."), ChatFormatting.DARK_PURPLE);
	}

	public static void free(ServerPlayer p) {
		Data.d.voided.remove(p.getUUID().toString());
		Data.markDirty();
		Fx.cmd(p, "gamemode survival @s");
		Fx.tp(p, "minecraft:overworld", 0.5, 120, 0.5);
		Fx.effect(p, "slow_falling", 30, 0);
		Fx.say(p, "You have been freed from the void.", ChatFormatting.GREEN);
	}

	private static long cooldown() {
		return Cfg.i("port.trap-cooldown-seconds", 10800);
	}

	/** Returns true if someone was banished. */
	private static boolean trap(ServerPlayer owner, ServerPlayer victim) {
		if (inVoid(victim)) return false;
		if (Trust.trusts(owner, victim, "port")) return false;
		Data.setCooldown("port:" + owner.getUUID(), cooldown());
		send(victim);
		Fx.say(owner, msg("attacker", "{victim} was cast into the void.").replace("{victim}", Fx.name(victim)), ChatFormatting.DARK_PURPLE);
		return true;
	}

	/** Hit someone with a Port. */
	public static void hit(ServerPlayer p, ServerPlayer victim) {
		long left = Data.left("port:" + p.getUUID());
		if (left > 0) {
			Fx.bar(p, "Port on cooldown: " + Restrictor.fmt(left), ChatFormatting.DARK_PURPLE);
			return;
		}
		trap(p, victim);
	}

	// ------------------------------------------------------------------ placing / breaking
	public static void placed(ServerPlayer p, ItemStack held, BlockHitResult hit) {
		Pending pd = new Pending();
		pd.owner = UUID.fromString(Ids.strTag(held, "owner", p.getUUID().toString()));
		pd.dim = Fx.dimId(p);
		pd.a = hit.getBlockPos().relative(hit.getDirection());
		pd.b = hit.getBlockPos();
		pending.add(pd);
	}

	public static Data.PortBlock at(String dim, BlockPos pos) {
		for (Data.PortBlock b : Data.d.ports) if (b.loc.same(dim, pos.getX(), pos.getY(), pos.getZ())) return b;
		return null;
	}

	/** A placed Port block was broken: hand the Port (with its owner) back instead of a plain rose. */
	public static boolean onBreak(ServerPlayer p, ServerLevel level, BlockPos pos) {
		Data.PortBlock b = at(Fx.dimId(level), pos);
		if (b == null) return false;
		Data.d.ports.remove(b);
		Data.markDirty();
		level.removeBlock(pos, false);
		Ids.give(p, Ids.portSpec(b.owner), 1);
		return true;
	}

	public static void tick(long t) {
		if (!pending.isEmpty()) {
			List<Pending> done = new ArrayList<>();
			for (Pending pd : pending) {
				pd.ticks++;
				ServerLevel l = Fx.level(pd.dim);
				if (l == null) {
					done.add(pd);
					continue;
				}
				for (BlockPos pos : new BlockPos[] {pd.a, pd.b}) {
					if (l.getBlockState(pos).is(Blocks.WITHER_ROSE) && at(pd.dim, pos) == null) {
						Data.PortBlock b = new Data.PortBlock();
						b.loc = new Data.Loc(pd.dim, pos.getX(), pos.getY(), pos.getZ());
						b.owner = pd.owner.toString();
						Data.d.ports.add(b);
						Data.markDirty();
						done.add(pd);
						break;
					}
				}
				if (pd.ticks > 10) done.add(pd);
			}
			pending.removeAll(done);
		}
		for (Data.PortBlock b : new ArrayList<>(Data.d.ports)) {
			ServerLevel l = Fx.level(b.loc.dim);
			if (l == null) continue;
			BlockPos pos = new BlockPos(b.loc.x, b.loc.y, b.loc.z);
			if (!l.getBlockState(pos).is(Blocks.WITHER_ROSE)) {
				Data.d.ports.remove(b);
				Data.markDirty();
				continue;
			}
			AABB box = new AABB(pos);
			UUID ownerId = UUID.fromString(b.owner);
			ServerPlayer owner = Fx.player(ownerId);
			for (ServerPlayer p : l.players()) {
				if (!p.getBoundingBox().intersects(box) || p.isSpectator()) continue;
				if (p.getUUID().equals(ownerId) && p.isShiftKeyDown()) {
					Data.d.ports.remove(b);
					Data.markDirty();
					l.removeBlock(pos, false);
					Ids.give(p, Ids.portSpec(b.owner), 1);
					Fx.say(p, msg("reclaimed", "Your Port returns to you."), ChatFormatting.DARK_PURPLE);
					break;
				}
				if (Data.left("port:" + b.owner) > 0) continue;
				if (owner != null) {
					if (!trap(owner, p)) continue;
				} else {
					if (inVoid(p)) continue;
					Data.setCooldown("port:" + b.owner, cooldown());
					send(p);
				}
			}
		}
	}

	// ------------------------------------------------------------------ the void dimension
	public static void voidTick(long t) {
		if (t % 20 != 0) return;
		for (ServerPlayer p : Fx.players()) {
			boolean inV = inVoid(p);
			if (inV && !p.isCreative() && !p.isSpectator()) {
				Fx.cmd(p, "gamemode adventure @s");
				Data.d.voided.add(p.getUUID().toString());
			} else if (!inV && Data.d.voided.contains(p.getUUID().toString())) {
				Data.d.voided.remove(p.getUUID().toString());
				Data.markDirty();
				if (!p.isCreative() && !p.isSpectator()) Fx.cmd(p, "gamemode survival @s");
			}
		}
	}

	public static boolean locked(ServerPlayer p) {
		return Cfg.b("port.void-world-locked", true) && inVoid(p) && !Perm.admin(p);
	}

	public static Map<String, String> unused() {
		return new HashMap<>();
	}
}
