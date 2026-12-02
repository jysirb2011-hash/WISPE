package dev.wispsmp;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.item.component.ItemLore;

/**
 * Restrictor: a Restrictor holds ONE item. Hit a player with it and they can no longer use that item
 * (until you lift it). Because a datapack/mod can't hook the crafting grid server-side for vanilla clients,
 * you load it by sneak + right-clicking with the item in your offhand.
 */
public final class Restrictor {
	private Restrictor() {}

	// ------------------------------------------------------------------ keys
	public static String keyOf(ItemStack s) {
		String id = Ids.of(s);
		if (!id.isEmpty()) return "wisp:" + id;
		return BuiltInRegistries.ITEM.getKey(s.getItem()).toString();
	}

	public static String labelOf(ItemStack s) {
		return s.getHoverName().getString();
	}

	public static boolean isRestrictor(ItemStack s) {
		return Ids.is(s, "restrictor");
	}

	public static boolean isLoaded(ItemStack s) {
		return isRestrictor(s) && Ids.intTag(s, "loaded", 0) == 1;
	}

	// ------------------------------------------------------------------ lookup
	private static boolean live(Long expiry) {
		return expiry != null && (expiry == 0 || expiry > Fx.now());
	}

	public static boolean blockedKey(ServerPlayer p, String key) {
		for (String g : Data.d.globals) {
			if (g.startsWith(key + "|")) return !Perm.admin(p);
		}
		String me = p.getUUID().toString();
		for (Data.Restr r : Data.d.restr.values()) {
			if (r.key.equals(key) && live(r.victims.get(me))) return true;
		}
		return false;
	}

	public static boolean blocked(ServerPlayer p, ItemStack s) {
		if (s == null || s.isEmpty() || isRestrictor(s)) return false;
		return blockedKey(p, keyOf(s));
	}

	/** Used by event hooks: returns true (and tells the player) if this item is off limits. */
	public static boolean deny(ServerPlayer p, ItemStack s) {
		if (!blocked(p, s)) return false;
		Fx.bar(p, "You can't use " + labelOf(s) + " (restricted).", ChatFormatting.RED);
		return true;
	}

	// ------------------------------------------------------------------ cooldowns
	private static long cooldownFor(String key, int upgraded) {
		String base = "restrictor.cooldowns." + (upgraded == 1 ? "upgraded" : "normal");
		JsonObject items = Cfg.obj(base + ".items");
		String name = key.substring(key.indexOf(':') + 1).toUpperCase();
		JsonElement e = items.get(name);
		if (e != null) {
			try {
				return e.getAsLong();
			} catch (Exception ignored) {
			}
		}
		return Cfg.i(base + ".default", upgraded == 1 ? 0 : 3600);
	}

	// ------------------------------------------------------------------ hit
	/** Left-click a player with a loaded Restrictor. */
	public static void hit(ServerPlayer p, ServerPlayer victim, ItemStack st) {
		if (!isLoaded(st)) {
			Fx.bar(p, "This Restrictor is empty. Sneak + right-click with an item in your offhand to load it.", ChatFormatting.RED);
			return;
		}
		Data.Restr r = Data.d.restr.get(String.valueOf(Ids.intTag(st, "rid", -1)));
		if (r == null) {
			Fx.bar(p, "This Restrictor's item is lost. Unload it (sneak + right-click).", ChatFormatting.RED);
			return;
		}
		if (Trust.trusts(p, victim, "restrictor")) {
			Fx.bar(p, Fx.name(victim) + " is trusted, so they're skipped.", ChatFormatting.GRAY);
			return;
		}
		String me = victim.getUUID().toString();
		if (live(r.victims.get(me))) {
			Fx.bar(p, Fx.name(victim) + " is already restricted by this Restrictor.", ChatFormatting.RED);
			return;
		}
		String ck = "restrictor:" + r.upgraded + ":" + p.getUUID();
		long left = Data.left(ck);
		if (left > 0) {
			Fx.bar(p, "Restrictor on cooldown: " + fmt(left), ChatFormatting.RED);
			return;
		}
		long expires = 0;
		boolean custom = r.key.startsWith("wisp:");
		if (custom && Cfg.b("restrictor.custom-item-timer.enabled", false)) {
			expires = Fx.now() + Cfg.i("restrictor.custom-item-timer.seconds", 2700) * 1000L;
		} else if (Cfg.b("restrictor.timer.enabled", false)) {
			expires = Fx.now() + Cfg.i("restrictor.timer.seconds", 3600) * 1000L;
		}
		r.victims.put(me, expires);
		Data.setCooldown(ck, cooldownFor(r.key, r.upgraded));
		Data.markDirty();
		Fx.sound(victim, "minecraft:block.iron_chain.place", 1f, 1f);
		Fx.say(victim, "You have been restricted: you can no longer use " + r.label + ".", ChatFormatting.RED);
		Fx.say(p, "Restricted " + Fx.name(victim) + " from using " + r.label + ".", ChatFormatting.GREEN);
	}

	public static String fmt(long s) {
		if (s >= 3600) return (s / 3600) + "h " + ((s % 3600) / 60) + "m";
		if (s >= 60) return (s / 60) + "m " + (s % 60) + "s";
		return s + "s";
	}

	// ------------------------------------------------------------------ load / unload (sneak + right-click)
	public static boolean onUse(ServerPlayer p, ItemStack st) {
		if (!isRestrictor(st) || !p.isShiftKeyDown()) return false;
		if (isLoaded(st)) {
			unload(p, st);
		} else {
			load(p, st);
		}
		return true;
	}

	private static void load(ServerPlayer p, ItemStack st) {
		ItemStack off = p.getOffhandItem();
		if (off.isEmpty()) {
			Fx.bar(p, "Put the item you want to restrict in your offhand first.", ChatFormatting.RED);
			return;
		}
		if (isRestrictor(off)) {
			Fx.bar(p, "You can't load a Restrictor into a Restrictor.", ChatFormatting.RED);
			return;
		}
		ItemStack taken = off.copy();
		taken.setCount(1);
		off.shrink(1);
		Data.Restr r = new Data.Restr();
		r.id = Data.d.nextRid++;
		r.key = keyOf(taken);
		r.label = labelOf(taken);
		r.owner = p.getUUID().toString();
		r.upgraded = Ids.intTag(st, "upgraded", 0);
		Data.d.restr.put(String.valueOf(r.id), r);
		Data.markDirty();
		CompoundTag tag = new CompoundTag();
		tag.putString("wisp", "restrictor");
		tag.putInt("loaded", 1);
		tag.putInt("upgraded", r.upgraded);
		tag.putInt("rid", r.id);
		st.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
		st.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(List.of(taken)));
		st.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true);
		st.set(DataComponents.LORE, new ItemLore(List.of(
			Component.literal("Restricts: " + r.label).withStyle(s -> s.withColor(ChatFormatting.GRAY).withItalic(false)),
			Component.literal("Hit a player to restrict them from it.").withStyle(s -> s.withColor(ChatFormatting.GRAY).withItalic(false)))));
		Fx.sound(p, "minecraft:block.anvil.use", 1f, 1f);
		Fx.say(p, "Restrictor loaded with " + r.label + ". Hit a player with it.", ChatFormatting.GREEN);
	}

	public static ItemStack contained(ItemStack st) {
		ItemContainerContents c = st.get(DataComponents.CONTAINER);
		if (c == null) return ItemStack.EMPTY;
		return c.stream().filter(s -> !s.isEmpty()).findFirst().orElse(ItemStack.EMPTY).copy();
	}

	private static void unload(ServerPlayer p, ItemStack st) {
		int rid = Ids.intTag(st, "rid", -1);
		ItemStack orig = contained(st);
		Data.d.restr.remove(String.valueOf(rid));
		Data.markDirty();
		CompoundTag tag = new CompoundTag();
		tag.putString("wisp", "restrictor");
		tag.putInt("loaded", 0);
		tag.putInt("upgraded", Ids.intTag(st, "upgraded", 0));
		st.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
		st.remove(DataComponents.CONTAINER);
		st.remove(DataComponents.ENCHANTMENT_GLINT_OVERRIDE);
		st.remove(DataComponents.LORE);
		if (!orig.isEmpty() && !p.getInventory().add(orig)) p.drop(orig, false);
		Fx.sound(p, "minecraft:block.grindstone.use", 1f, 1f);
		Fx.say(p, "Restrictor unloaded. Everyone it restricted gets their items back.", ChatFormatting.GREEN);
	}

	// ------------------------------------------------------------------ lift menu (right-click a player)
	public static boolean openLiftMenu(ServerPlayer p, ServerPlayer victim) {
		if (!isRestrictor(p.getMainHandItem()) && !isRestrictor(p.getOffhandItem())) return false;
		Gui.Builder b = new Gui.Builder("Lift a restriction on " + Fx.name(victim), 3);
		int slot = 0;
		String vid = victim.getUUID().toString();
		for (Data.Restr r : Data.d.restr.values()) {
			if (!r.owner.equals(p.getUUID().toString()) || !live(r.victims.get(vid)) || slot >= 27) continue;
			final Data.Restr rr = r;
			b.set(slot++, Gui.icon(Items.PAPER, rr.label, ChatFormatting.GREEN, "Click to lift this restriction."), (pl, btn, ct) -> {
				rr.victims.remove(vid);
				Data.markDirty();
				pl.closeContainer();
				Fx.sound(victim, "minecraft:block.iron_chain.break", 1f, 1f);
				Fx.say(victim, "You are no longer restricted from using " + rr.label + ".", ChatFormatting.GREEN);
				Fx.say(pl, "Lifted " + rr.label + " for " + Fx.name(victim) + ".", ChatFormatting.GREEN);
			});
		}
		if (slot == 0) {
			Fx.bar(p, Fx.name(victim) + " has nothing you restricted.", ChatFormatting.GRAY);
			return true;
		}
		b.open(p);
		return true;
	}

	// ------------------------------------------------------------------ tick: armor / totem / expiry
	public static void tick(long t) {
		if (t % 10 != 0) return;
		for (ServerPlayer p : Fx.players()) {
			for (EquipmentSlot es : new EquipmentSlot[] {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET, EquipmentSlot.OFFHAND}) {
				ItemStack s = p.getItemBySlot(es);
				if (!s.isEmpty() && blocked(p, s)) {
					ItemStack copy = s.copy();
					p.setItemSlot(es, ItemStack.EMPTY);
					if (!p.getInventory().add(copy)) p.drop(copy, false);
					Fx.bar(p, "You can't use " + labelOf(copy) + " (restricted).", ChatFormatting.RED);
				}
			}
		}
		if (t % 100 == 0) {
			long now = Fx.now();
			for (Data.Restr r : Data.d.restr.values()) {
				List<String> gone = new ArrayList<>();
				for (Map.Entry<String, Long> en : r.victims.entrySet()) {
					if (en.getValue() != 0 && en.getValue() <= now) gone.add(en.getKey());
				}
				for (String g : gone) {
					r.victims.remove(g);
					ServerPlayer v = Fx.player(UUID.fromString(g));
					if (v != null) Fx.say(v, "You are no longer restricted from using " + r.label + ".", ChatFormatting.GREEN);
					Data.markDirty();
				}
			}
		}
	}

	// ------------------------------------------------------------------ admin helpers
	public static void clearPlayer(ServerPlayer target) {
		String id = target.getUUID().toString();
		for (Data.Restr r : Data.d.restr.values()) r.victims.remove(id);
		Data.markDirty();
	}

	public static void clearAll() {
		for (Data.Restr r : Data.d.restr.values()) r.victims.clear();
		Data.markDirty();
	}

	public static List<String> describe() {
		List<String> out = new ArrayList<>();
		for (Data.Restr r : Data.d.restr.values()) {
			StringBuilder sb = new StringBuilder("#" + r.id + " " + r.label + " -> ");
			int n = 0;
			for (String v : r.victims.keySet()) {
				ServerPlayer pl = Fx.player(UUID.fromString(v));
				sb.append(pl != null ? Fx.name(pl) : v.substring(0, 8)).append(' ');
				n++;
			}
			if (n == 0) sb.append("(nobody)");
			out.add(sb.toString());
		}
		for (String g : Data.d.globals) out.add("GLOBAL " + g.substring(g.indexOf('|') + 1));
		return out;
	}
}
