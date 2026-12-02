package dev.wispsmp;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

/** Iron Guard (Resistance), Diamond Gale (Speed), Netherite Fury (Strength) while held. */
public final class Swords {
	private Swords() {}

	public static void tick(long t) {
		if (t % 5 != 0) return;
		int iron = Cfg.i("swords.levels.iron", 4) - 1;
		int diamond = Cfg.i("swords.levels.diamond", 3) - 1;
		int netherite = Cfg.i("swords.levels.netherite", 2) - 1;
		for (ServerPlayer p : Fx.players()) {
			boolean i = false, d = false, n = false;
			for (ItemStack s : new ItemStack[] {p.getMainHandItem(), p.getOffhandItem()}) {
				switch (Ids.of(s)) {
					case "sword_iron" -> i = true;
					case "sword_diamond" -> d = true;
					case "sword_netherite" -> n = true;
					case "tool_fractured" -> Fx.effect(p, "haste", 1, 4);
					default -> {}
				}
			}
			if (i) Fx.effect(p, "resistance", 1, iron);
			if (d) Fx.effect(p, "speed", 1, diamond);
			if (n) Fx.effect(p, "strength", 1, netherite);
		}
	}
}
