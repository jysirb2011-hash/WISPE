package dev.wispsmp;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.ButtonBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.BlockHitResult;

/** TP Button and Levitation Button: pressing one hits the nearest other player. */
public final class Buttons {
	private static final class Pending {
		String dim, kind, tpDim;
		int x, y, z;
		BlockPos a, b;
		int ticks;
	}

	private static final List<Pending> pending = new ArrayList<>();
	private static final Map<String, Boolean> wasPowered = new HashMap<>();

	private Buttons() {}

	public static void placed(ServerPlayer p, ItemStack held, BlockHitResult hit) {
		Pending pd = new Pending();
		pd.dim = Fx.dimId(p);
		pd.kind = Ids.of(held).equals("tpbutton") ? "tp" : "lev";
		pd.tpDim = Ids.strTag(held, "dim", "minecraft:overworld");
		pd.x = Ids.intTag(held, "x", 0);
		pd.y = Ids.intTag(held, "y", 64);
		pd.z = Ids.intTag(held, "z", 0);
		pd.a = hit.getBlockPos().relative(hit.getDirection());
		pd.b = hit.getBlockPos();
		pending.add(pd);
	}

	private static String key(Data.ButtonBlock b) {
		return b.loc.dim + b.loc.x + "," + b.loc.y + "," + b.loc.z;
	}

	public static Data.ButtonBlock at(String dim, BlockPos pos) {
		for (Data.ButtonBlock b : Data.d.buttons) if (b.loc.same(dim, pos.getX(), pos.getY(), pos.getZ())) return b;
		return null;
	}

	public static String specOf(Data.ButtonBlock b) {
		return b.kind.equals("tp") ? Ids.tpButtonSpec(b.dim, b.dx, b.dy, b.dz) : Ids.spec("levbutton");
	}

	public static boolean onBreak(ServerPlayer p, ServerLevel level, BlockPos pos) {
		Data.ButtonBlock b = at(Fx.dimId(level), pos);
		if (b == null) return false;
		Data.d.buttons.remove(b);
		Data.markDirty();
		level.removeBlock(pos, false);
		Ids.give(p, specOf(b), 1);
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
					if (l.getBlockState(pos).getBlock() instanceof ButtonBlock && at(pd.dim, pos) == null) {
						Data.ButtonBlock b = new Data.ButtonBlock();
						b.loc = new Data.Loc(pd.dim, pos.getX(), pos.getY(), pos.getZ());
						b.kind = pd.kind;
						b.dim = pd.tpDim;
						b.dx = pd.x;
						b.dy = pd.y;
						b.dz = pd.z;
						Data.d.buttons.add(b);
						Data.markDirty();
						done.add(pd);
						break;
					}
				}
				if (pd.ticks > 10) done.add(pd);
			}
			pending.removeAll(done);
		}
		for (Data.ButtonBlock b : new ArrayList<>(Data.d.buttons)) {
			ServerLevel l = Fx.level(b.loc.dim);
			if (l == null) continue;
			BlockPos pos = new BlockPos(b.loc.x, b.loc.y, b.loc.z);
			BlockState st = l.getBlockState(pos);
			if (!(st.getBlock() instanceof ButtonBlock)) {
				Data.d.buttons.remove(b);
				Data.markDirty();
				continue;
			}
			boolean on = st.hasProperty(BlockStateProperties.POWERED) && st.getValue(BlockStateProperties.POWERED);
			boolean was = wasPowered.getOrDefault(key(b), false);
			wasPowered.put(key(b), on);
			if (on && !was) press(l, pos, b);
		}
	}

	private static void press(ServerLevel l, BlockPos pos, Data.ButtonBlock b) {
		double range = Cfg.d("buttons.range", 32);
		ServerPlayer presser = null;
		double pd = 8 * 8;
		for (ServerPlayer p : l.players()) {
			double d = p.distanceToSqr(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5);
			if (d < pd) {
				pd = d;
				presser = p;
			}
		}
		ServerPlayer target = null;
		double td = range * range;
		for (ServerPlayer p : l.players()) {
			if (p == presser || p.isSpectator()) continue;
			if (presser != null && Trust.trusts(presser, p, "buttons")) continue;
			double d = p.distanceToSqr(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5);
			if (d < td) {
				td = d;
				target = p;
			}
		}
		if (target == null) return;
		if (b.kind.equals("tp")) {
			Fx.tp(target, b.dim, b.dx + 0.5, b.dy, b.dz + 0.5);
			Fx.sound(target, "minecraft:entity.enderman.teleport", 1f, 1f);
			Fx.say(target, "A button pulled you somewhere...", ChatFormatting.LIGHT_PURPLE);
		} else {
			if (Cfg.b("buttons.levitation.custom", false)) {
				Fx.effect(target, "levitation", Cfg.i("buttons.levitation.seconds", 10), Cfg.i("buttons.levitation.level", 10) - 1);
			} else {
				Fx.effect(target, "levitation", -1, 9);
			}
			Fx.say(target, "Something is lifting you off the ground...", ChatFormatting.WHITE);
		}
	}
}
