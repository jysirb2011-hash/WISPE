package dev.wispsmp;

import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;

/** Identifies the plugin's custom items by the "wisp" string in their custom_data, and builds /give specs. */
public final class Ids {
	private Ids() {}

	public static String of(ItemStack s) {
		if (s == null || s.isEmpty()) return "";
		CustomData cd = s.get(DataComponents.CUSTOM_DATA);
		if (cd == null) return "";
		return cd.copyTag().getStringOr("wisp", "");
	}

	public static boolean is(ItemStack s, String id) {
		return of(s).equals(id);
	}

	public static boolean holds(Player p, String id) {
		return is(p.getMainHandItem(), id) || is(p.getOffhandItem(), id);
	}

	public static boolean has(Player p, String id) {
		Inventory inv = p.getInventory();
		for (int i = 0; i < inv.getContainerSize(); i++) {
			if (is(inv.getItem(i), id)) return true;
		}
		return false;
	}

	public static int intTag(ItemStack s, String key, int d) {
		CustomData cd = s.get(DataComponents.CUSTOM_DATA);
		return cd == null ? d : cd.copyTag().getIntOr(key, d);
	}

	public static String strTag(ItemStack s, String key, String d) {
		CustomData cd = s.get(DataComponents.CUSTOM_DATA);
		return cd == null ? d : cd.copyTag().getStringOr(key, d);
	}

	// ------------------------------------------------------------------ specs
	private static String name(String text, String color) {
		return "custom_name={text:\"" + Fx.esc(text) + "\",color:\"" + color + "\",italic:false}";
	}

	private static final String HIDE = "tooltip_display={hidden_components:[\"minecraft:enchantments\",\"minecraft:unbreakable\"]}";

	public static String spec(String id) {
		return switch (id) {
			case "division" -> "minecraft:fishing_rod[" + name("Division", "light_purple") + ",unbreakable={},enchantments={\"minecraft:unbreaking\":1}," + HIDE + ",custom_data={wisp:\"division\"}]";
			case "thing1" -> "minecraft:blaze_rod[" + name("Thing 1", "red") + ",enchantment_glint_override=true,max_stack_size=1,custom_data={wisp:\"thing1\"}]";
			case "thing2" -> "minecraft:amethyst_shard[" + name("Thing 2", "dark_purple") + ",enchantment_glint_override=true,max_stack_size=1,custom_data={wisp:\"thing2\"}]";
			case "sword_iron" -> "minecraft:iron_sword[" + name("Iron Guard", "gray") + ",custom_data={wisp:\"sword_iron\"}]";
			case "sword_diamond" -> "minecraft:diamond_sword[" + name("Diamond Gale", "aqua") + ",custom_data={wisp:\"sword_diamond\"}]";
			case "sword_netherite" -> "minecraft:netherite_sword[" + name("Netherite Fury", "dark_red") + ",custom_data={wisp:\"sword_netherite\"}]";
			case "snorlax" -> "minecraft:snowball[" + name("Snorlax", "aqua") + ",custom_data={wisp:\"snorlax\"}]";
			case "dilation" -> "minecraft:clock[" + name("Dilation", "aqua") + ",max_stack_size=1,custom_data={wisp:\"dilation\"}]";
			case "finder" -> "minecraft:compass[" + name("Player Finder", "gold") + ",max_stack_size=1,custom_data={wisp:\"finder\"}]";
			case "potion_resistance" -> "minecraft:splash_potion[" + name("Resistance 99", "light_purple") + ",potion_contents={custom_color:9520880,custom_effects:[{id:\"minecraft:resistance\",amplifier:98,duration:600}]},custom_data={wisp:\"potion_resistance\"}]";
			case "potion_luck" -> "minecraft:splash_potion[" + name("Luck", "light_purple") + ",potion_contents={custom_color:9520880,custom_effects:[{id:\"minecraft:luck\",amplifier:0,duration:6000}]},custom_data={wisp:\"potion_luck\"}]";
			case "restrictor" -> "minecraft:comparator[" + name("Restrictor", "red") + ",max_stack_size=1,custom_data={wisp:\"restrictor\",loaded:0,upgraded:0}]";
			case "restrictor_upgraded" -> "minecraft:comparator[" + name("Upgraded Restrictor", "red") + ",max_stack_size=1,custom_data={wisp:\"restrictor\",loaded:0,upgraded:1}]";
			case "egg" -> "minecraft:dragon_egg[custom_name={text:\"Scaling\",color:\"dark_purple\",bold:true,italic:false,obfuscated:false},rarity=\"epic\",max_stack_size=1,custom_data={wisp:\"egg\"}]";
			case "levbutton" -> "minecraft:oak_button[" + name("Levitation Button", "white") + ",max_stack_size=1,custom_data={wisp:\"levbutton\"}]";
			case "silhouette" -> "minecraft:netherite_chestplate[" + name("Silhouette", "dark_gray") + ",enchantments={\"minecraft:mending\":1},max_damage=72000,max_stack_size=1,custom_data={wisp:\"silhouette\"}]";
			case "index" -> "minecraft:black_bundle[" + name("Index", "dark_gray") + ",max_stack_size=1,custom_data={wisp:\"index\"}]";
			case "eye" -> "minecraft:ender_eye[" + name("Eye of Revival", "light_purple") + ",enchantment_glint_override=true,custom_data={wisp:\"eye\",revives:1}]";
			case "fractured" -> "minecraft:netherite_pickaxe[" + name("Fractured", "red") + ",enchantments={\"minecraft:efficiency\":5,\"minecraft:unbreaking\":3},custom_data={wisp:\"tool_fractured\"}]";
			case "lumber" -> "minecraft:netherite_axe[" + name("Lumber", "light_purple") + ",enchantments={\"minecraft:efficiency\":5,\"minecraft:unbreaking\":3},custom_data={wisp:\"tool_lumber\"}]";
			case "burrow" -> "minecraft:netherite_shovel[" + name("Burrow", "light_purple") + ",enchantments={\"minecraft:efficiency\":5,\"minecraft:unbreaking\":3},custom_data={wisp:\"tool_burrow\"}]";
			case "ticket" -> "minecraft:allium[" + name("One Way Ticket", "aqua") + ",enchantment_glint_override=true,max_stack_size=1,custom_data={wisp:\"ticket\"}]";
			case "portalwand" -> "minecraft:breeze_rod[" + name("Portal Wand", "light_purple") + ",enchantment_glint_override=true,max_stack_size=1,custom_data={wisp:\"portalwand\"}]";
			default -> null;
		};
	}

	public static String portSpec(String ownerUuid) {
		return "minecraft:wither_rose[" + name("Port", "dark_purple") + ",max_stack_size=1,custom_data={wisp:\"port\",owner:\"" + ownerUuid + "\"}]";
	}

	public static String tpButtonSpec(String dim, int x, int y, int z) {
		return "minecraft:oak_button[" + name("TP Button", "light_purple") + ",max_stack_size=1,custom_data={wisp:\"tpbutton\",dim:\"" + dim + "\",x:" + x + ",y:" + y + ",z:" + z + "}]";
	}

	public static void give(ServerPlayer p, String spec, int count) {
		Fx.cmd(p, "give @s " + spec + " " + count);
	}

	public static boolean give(ServerPlayer p, String id) {
		String s = spec(id);
		if (s == null) return false;
		give(p, s, 1);
		return true;
	}

	public static final String[] ALL = {"division", "thing1", "thing2", "sword_iron", "sword_diamond", "sword_netherite", "snorlax", "dilation",
		"finder", "potion_resistance", "potion_luck", "restrictor", "restrictor_upgraded", "egg", "levbutton", "silhouette", "index", "eye",
		"fractured", "lumber", "burrow", "ticket", "portalwand"};
}
