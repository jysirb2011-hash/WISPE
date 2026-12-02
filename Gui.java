package dev.wispsmp;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;

/** A server-side chest menu: vanilla clients see a normal chest, we decide what every click does. */
public final class Gui extends ChestMenu {
	public interface Click {
		void on(ServerPlayer p, int button, ClickType type);
	}

	private final Click[] handlers;
	private final int size;
	private final SimpleContainer box;

	private Gui(int id, Inventory inv, SimpleContainer c, int rows, Click[] handlers) {
		super(typeFor(rows), id, inv, c, rows);
		this.handlers = handlers;
		this.size = rows * 9;
		this.box = c;
	}

	private static MenuType<ChestMenu> typeFor(int rows) {
		return switch (rows) {
			case 1 -> MenuType.GENERIC_9x1;
			case 2 -> MenuType.GENERIC_9x2;
			case 3 -> MenuType.GENERIC_9x3;
			case 4 -> MenuType.GENERIC_9x4;
			case 5 -> MenuType.GENERIC_9x5;
			default -> MenuType.GENERIC_9x6;
		};
	}

	@Override
	public void clicked(int slotId, int button, ClickType clickType, Player player) {
		if (slotId >= 0 && slotId < size && handlers[slotId] != null && player instanceof ServerPlayer sp) {
			handlers[slotId].on(sp, button, clickType);
		}
		this.sendAllDataToRemote();
	}

	@Override
	public ItemStack quickMoveStack(Player player, int index) {
		return ItemStack.EMPTY;
	}

	@Override
	public boolean stillValid(Player player) {
		return true;
	}

	/** Replace a slot while the menu is open. */
	public void set(int slot, ItemStack stack) {
		box.setItem(slot, stack);
		this.sendAllDataToRemote();
	}

	// ------------------------------------------------------------------ builder
	public static final class Builder {
		private final int rows;
		private final Component title;
		private final SimpleContainer box;
		private final Click[] handlers;

		public Builder(String title, int rows) {
			this.rows = rows;
			this.title = Component.literal(title);
			this.box = new SimpleContainer(rows * 9);
			this.handlers = new Click[rows * 9];
		}

		public Builder set(int slot, ItemStack stack, Click click) {
			box.setItem(slot, stack);
			handlers[slot] = click;
			return this;
		}

		public Builder set(int slot, ItemStack stack) {
			box.setItem(slot, stack);
			return this;
		}

		public void open(ServerPlayer p) {
			p.openMenu(new SimpleMenuProvider((id, inv, pl) -> new Gui(id, inv, box, rows, handlers), title));
		}
	}

	// ------------------------------------------------------------------ icons
	public static ItemStack icon(Item item, String name, ChatFormatting color, String... lore) {
		ItemStack s = new ItemStack(item);
		s.set(DataComponents.CUSTOM_NAME, Component.literal(name).withStyle(st -> st.withColor(color).withItalic(false)));
		if (lore.length > 0) {
			List<Component> lines = new ArrayList<>();
			for (String l : lore) lines.add(Component.literal(l).withStyle(st -> st.withColor(ChatFormatting.GRAY).withItalic(false)));
			s.set(DataComponents.LORE, new ItemLore(lines));
		}
		return s;
	}

	public static ItemStack withLore(ItemStack stack, String... lore) {
		ItemStack s = stack.copy();
		List<Component> lines = new ArrayList<>();
		for (String l : lore) lines.add(Component.literal(l).withStyle(st -> st.withColor(ChatFormatting.GRAY).withItalic(false)));
		s.set(DataComponents.LORE, new ItemLore(lines));
		return s;
	}

	public static Container unused() {
		return null;
	}
}
