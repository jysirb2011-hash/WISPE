package dev.wispsmp;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.permissions.Permissions;

/**
 * The ONE place that checks "is this an operator". 1.21.11 moved permissions to source.permissions().
 * If this does not compile, use: Commands.hasPermission(Commands.LEVEL_GAMEMASTERS).test(source)
 */
public final class Perm {
	private Perm() {}

	public static boolean admin(CommandSourceStack s) {
		return s.permissions().hasPermission(Permissions.COMMANDS_GAMEMASTER);
	}

	public static boolean admin(ServerPlayer p) {
		return admin(p.createCommandSourceStack());
	}
}
