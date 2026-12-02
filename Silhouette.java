package dev.wispsmp;

import net.minecraft.ChatFormatting;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;

/** Silhouette (chestplate): invisible while it has durability; any hit drains it all. */
public final class Silhouette {
	private Silhouette() {}

	private static boolean working(ItemStack s) {
		return Ids.is(s, "silhouette") && s.getDamageValue() < s.getMaxDamage() - 1;
	}

	public static void tick(long t) {
		if (t % 20 != 0) return;
		int per = Cfg.i("silhouette.durability-per-second", 1);
		for (ServerPlayer p : Fx.players()) {
			ItemStack ch = p.getItemBySlot(EquipmentSlot.CHEST);
			if (!Ids.is(ch, "silhouette")) continue;
			if (!working(ch)) {
				Fx.bar(p, "Silhouette is spent. Mend it to use it again.", ChatFormatting.DARK_GRAY);
				continue;
			}
			ch.setDamageValue(Math.min(ch.getMaxDamage() - 1, ch.getDamageValue() + per));
			Fx.effect(p, "invisibility", 2, 0);
		}
	}

	public static void onDamage(LivingEntity e, DamageSource src, float amount) {
		if (!(e instanceof ServerPlayer p) || amount <= 0 || src.getEntity() == null || src.is(DamageTypes.GENERIC_KILL)) return;
		ItemStack ch = p.getItemBySlot(EquipmentSlot.CHEST);
		if (!working(ch)) return;
		ch.setDamageValue(ch.getMaxDamage() - 1);
		Fx.clearEffect(p, "invisibility");
		Fx.sound(p, "minecraft:block.glass.break", 1f, 1f);
		Fx.say(p, "You were hit while hidden: the Silhouette drained all at once.", ChatFormatting.DARK_GRAY);
	}
}
