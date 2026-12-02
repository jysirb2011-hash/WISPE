package dev.wispsmp;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.item.component.LodestoneTracker;

/** Player Finder (compass): right-click to pick who it points at (sneak = nearest). */
public final class Finder {
	private static final Map<UUID, UUID> target = new HashMap<>();

	private Finder() {}

	public static boolean onUse(ServerPlayer p, InteractionHand hand) {
		List<ServerPlayer> others = new ArrayList<>();
		for (ServerPlayer o : Fx.players()) if (o != p) others.add(o);
		if (others.isEmpty()) {
			Fx.bar(p, "Nobody else is online to track.", ChatFormatting.RED);
			return true;
		}
		ServerPlayer pick = null;
		if (p.isShiftKeyDown()) {
			double best = Double.MAX_VALUE;
			for (ServerPlayer o : others) {
				double d = o.level() == p.level() ? o.distanceToSqr(p) : Double.MAX_VALUE / 2;
				if (d < best) {
					best = d;
					pick = o;
				}
			}
		} else {
			UUID cur = target.get(p.getUUID());
			int idx = -1;
			for (int i = 0; i < others.size(); i++) if (others.get(i).getUUID().equals(cur)) idx = i;
			pick = others.get((idx + 1) % others.size());
		}
		target.put(p.getUUID(), pick.getUUID());
		Fx.bar(p, "Tracking " + Fx.name(pick), ChatFormatting.GOLD);
		update(p, p.getItemInHand(hand));
		return true;
	}

	public static void tick(long t) {
		if (t % 10 != 0) return;
		for (ServerPlayer p : Fx.players()) {
			update(p, p.getMainHandItem());
			update(p, p.getOffhandItem());
		}
	}

	private static void update(ServerPlayer p, ItemStack st) {
		if (!Ids.is(st, "finder")) return;
		UUID id = target.get(p.getUUID());
		ServerPlayer t = id == null ? null : Fx.player(id);
		if (t == null) {
			st.remove(DataComponents.LODESTONE_TRACKER);
			st.set(DataComponents.LORE, new ItemLore(List.of(Component.literal("Right-click to pick a player.").withStyle(s -> s.withColor(ChatFormatting.GRAY).withItalic(false)))));
			return;
		}
		st.set(DataComponents.LODESTONE_TRACKER, new LodestoneTracker(Optional.of(GlobalPos.of(t.level().dimension(), t.blockPosition())), false));
		String dist = t.level() == p.level() ? (int) Math.sqrt(t.distanceToSqr(p)) + " blocks" : "another dimension";
		st.set(DataComponents.LORE, new ItemLore(List.of(
			Component.literal("Tracking: " + Fx.name(t)).withStyle(s -> s.withColor(ChatFormatting.GOLD).withItalic(false)),
			Component.literal(dist).withStyle(s -> s.withColor(ChatFormatting.GRAY).withItalic(false)))));
	}
}
