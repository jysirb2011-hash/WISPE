package dev.wispsmp;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;

/** Index (black bundle): steal one item for a while, or scramble someone's inventory. */
public final class Index {
	private static final class Sess {
		int sid;
		UUID thief, victim;
		long until;
	}

	private static final List<Sess> sessions = new ArrayList<>();
	private static int nextSid = 1;

	private Index() {}

	// ------------------------------------------------------------------ open the steal menu (right-click a player)
	public static boolean open(ServerPlayer p, ServerPlayer victim) {
		if (!Ids.is(p.getMainHandItem(), "index")) return false;
		if (Trust.trusts(p, victim, "index")) {
			Fx.bar(p, Fx.name(victim) + " is trusted, so they're skipped.", ChatFormatting.GRAY);
			return true;
		}
		long left = Data.left("index:steal:" + p.getUUID());
		if (left > 0) {
			Fx.bar(p, "Index on cooldown: " + Restrictor.fmt(left), ChatFormatting.DARK_GRAY);
			return true;
		}
		Gui.Builder b = new Gui.Builder(Fx.name(victim) + "'s inventory", 6);
		Inventory inv = victim.getInventory();
		for (int i = 0; i < inv.getContainerSize(); i++) {
			ItemStack s = inv.getItem(i);
			if (s.isEmpty()) continue;
			int gs;
			if (i < 9) gs = 27 + i;
			else if (i < 36) gs = i - 9;
			else gs = 36 + (i - 36);
			if (gs >= 54) continue;
			final int slot = i;
			b.set(gs, s.copy(), (pl, btn, type) -> {
				pl.closeContainer();
				steal(pl, victim, slot);
			});
		}
		b.open(p);
		return true;
	}

	private static void steal(ServerPlayer p, ServerPlayer victim, int slot) {
		if (!Ids.is(p.getMainHandItem(), "index") || !victim.isAlive()) return;
		if (p.distanceToSqr(victim) > 12 * 12) {
			Fx.bar(p, "They're too far away now.", ChatFormatting.RED);
			return;
		}
		if (Data.left("index:steal:" + p.getUUID()) > 0) return;
		Inventory inv = victim.getInventory();
		ItemStack real = inv.getItem(slot);
		if (real.isEmpty()) {
			Fx.bar(p, "That slot is empty now.", ChatFormatting.RED);
			return;
		}
		ItemStack taken = real.copy();
		inv.setItem(slot, ItemStack.EMPTY);
		Sess s = new Sess();
		s.sid = nextSid++;
		s.thief = p.getUUID();
		s.victim = victim.getUUID();
		s.until = Fx.now() + Cfg.i("index.steal-seconds", 300) * 1000L;
		sessions.add(s);
		CustomData.update(DataComponents.CUSTOM_DATA, taken, tag -> tag.putInt("istl", s.sid));
		p.setItemInHand(InteractionHand.MAIN_HAND, taken);
		Data.setCooldown("index:steal:" + p.getUUID(), Cfg.i("index.steal-cooldown-seconds", 600));
		Fx.sound(p, "minecraft:item.bundle.remove_one", 1f, 1f);
		String what = taken.getHoverName().getString();
		Fx.say(p, "You took " + what + ". It's yours for " + Cfg.i("index.steal-seconds", 300) + " seconds.", ChatFormatting.GREEN);
		if (Cfg.b("index.notify-item", true)) Fx.say(victim, Fx.name(p) + " stole " + what + " from you!", ChatFormatting.RED);
		else Fx.say(victim, Fx.name(p) + " stole something from you!", ChatFormatting.RED);
	}

	// ------------------------------------------------------------------ scramble (hit someone with the Index)
	public static void scramble(ServerPlayer p, ServerPlayer victim) {
		if (Trust.trusts(p, victim, "index")) return;
		long left = Data.left("index:scramble:" + p.getUUID());
		if (left > 0) {
			Fx.bar(p, "Scramble on cooldown: " + Restrictor.fmt(left), ChatFormatting.DARK_GRAY);
			return;
		}
		Data.setCooldown("index:scramble:" + p.getUUID(), Cfg.i("index.scramble-cooldown-seconds", 90));
		Inventory inv = victim.getInventory();
		List<ItemStack> all = new ArrayList<>();
		for (int i = 0; i < 36; i++) all.add(inv.getItem(i).copy());
		Collections.shuffle(all);
		for (int i = 0; i < 36; i++) inv.setItem(i, all.get(i));
		Fx.say(victim, "Your inventory was scrambled!", ChatFormatting.RED);
		Fx.bar(p, "Scrambled " + Fx.name(victim) + "'s inventory.", ChatFormatting.GREEN);
		Fx.sound(victim, "minecraft:entity.item.pickup", 1f, 0.6f);
	}

	// ------------------------------------------------------------------ giving it back
	private static ItemStack findMarked(ServerPlayer p, int sid, boolean remove) {
		Inventory inv = p.getInventory();
		for (int i = 0; i < inv.getContainerSize(); i++) {
			ItemStack s = inv.getItem(i);
			if (s.isEmpty() || Ids.intTag(s, "istl", -1) != sid) continue;
			ItemStack out = s.copy();
			if (remove) inv.setItem(i, ItemStack.EMPTY);
			return out;
		}
		return ItemStack.EMPTY;
	}

	private static void finish(Sess s, ServerPlayer thief, ServerPlayer victim) {
		ItemStack back = findMarked(thief, s.sid, true);
		if (!back.isEmpty()) {
			CustomData.update(DataComponents.CUSTOM_DATA, back, tag -> tag.remove("istl"));
			Inventory inv = victim.getInventory();
			int slot = 9 + Fx.RNG.nextInt(27);
			ItemStack old = inv.getItem(slot);
			if (!old.isEmpty()) victim.drop(old.copy(), false);
			inv.setItem(slot, back);
			Fx.say(victim, "Your stolen " + back.getHoverName().getString() + " was returned to your inventory.", ChatFormatting.GREEN);
		}
		Ids.give(thief, "index");
		Fx.say(thief, "Time's up: the item went home and the Index returned to you.", ChatFormatting.GRAY);
	}

	public static void tick(long t) {
		if (t % 20 != 0 || sessions.isEmpty()) return;
		long now = Fx.now();
		for (Sess s : new ArrayList<>(sessions)) {
			if (s.until > now) continue;
			ServerPlayer thief = Fx.player(s.thief);
			ServerPlayer victim = Fx.player(s.victim);
			if (thief == null || victim == null) continue;
			sessions.remove(s);
			finish(s, thief, victim);
		}
	}

	/** Server stopping: hand everything back now. */
	public static void flush() {
		for (Sess s : new ArrayList<>(sessions)) {
			ServerPlayer thief = Fx.player(s.thief);
			ServerPlayer victim = Fx.player(s.victim);
			if (thief != null && victim != null) finish(s, thief, victim);
		}
		sessions.clear();
	}

	public static ItemStack icon() {
		return new ItemStack(Items.BLACK_BUNDLE);
	}
}
