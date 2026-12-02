package dev.wispsmp;

import com.mojang.brigadier.exceptions.CommandSyntaxException;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec2;
import net.minecraft.world.phys.Vec3;

/**
 * Small helpers. Most gameplay effects (effects, particles, sounds, teleports, items) are done by running
 * vanilla commands as the server, so the mod does not depend on many fragile Minecraft internals.
 */
public final class Fx {
	public static MinecraftServer server;
	public static final Random RNG = new Random();

	private Fx() {}

	// ---------------------------------------------------------------- commands
	private static String strip(String c) {
		return c.startsWith("/") ? c.substring(1) : c;
	}

	public static CommandSourceStack source(Entity e) {
		return server.createCommandSourceStack()
			.withEntity(e)
			.withPosition(e.position())
			.withLevel((ServerLevel) e.level())
			.withRotation(new Vec2(e.getXRot(), e.getYRot()))
			.withSuppressedOutput();
	}

	public static CommandSourceStack source(ServerLevel level, Vec3 pos) {
		return server.createCommandSourceStack().withLevel(level).withPosition(pos).withSuppressedOutput();
	}

	public static int run(CommandSourceStack s, String c) {
		try {
			return server.getCommands().getDispatcher().execute(strip(c), s);
		} catch (CommandSyntaxException ex) {
			return 0;
		} catch (RuntimeException ex) {
			return 0;
		}
	}

	/** Run a command as an entity, at its position. */
	public static int cmd(Entity e, String c) {
		return run(source(e), c);
	}

	/** Run a command as the server, in a level, at a position. */
	public static int cmdAt(ServerLevel l, Vec3 p, String c) {
		return run(source(l, p), c);
	}

	/** Run a command as the server (overworld spawn). */
	public static int cmd(String c) {
		return run(server.createCommandSourceStack().withSuppressedOutput(), c);
	}

	public static String num(double d) {
		return String.format(Locale.ROOT, "%.3f", d);
	}

	/** Escape text for use inside a double-quoted SNBT string. */
	public static String esc(String s) {
		return s.replace("\\", "\\\\").replace("\"", "\\\"");
	}

	// ---------------------------------------------------------------- dimensions
	public static String dimId(Level l) {
		String s = l.dimension().toString(); // ResourceKey[minecraft:dimension / minecraft:overworld]
		int i = s.lastIndexOf('/');
		int j = s.lastIndexOf(']');
		return s.substring(i + 1, j).trim();
	}

	public static String dimId(Entity e) {
		return dimId(e.level());
	}

	public static ServerLevel level(String id) {
		for (ServerLevel l : server.getAllLevels()) {
			if (dimId(l).equals(id)) return l;
		}
		return null;
	}

	public static ServerLevel overworld() {
		return level("minecraft:overworld");
	}

	public static ServerLevel levelOr(String id) {
		if (id == null || id.isEmpty()) return overworld();
		ServerLevel l = level(id);
		if (l == null && !id.contains(":")) l = level("minecraft:" + id);
		return l == null ? overworld() : l;
	}

	// ---------------------------------------------------------------- teleport
	public static void tp(Entity e, String dim, double x, double y, double z) {
		cmd(e, "execute in " + dim + " run tp @s " + num(x) + " " + num(y) + " " + num(z));
	}

	public static void tp(Entity e, ServerLevel l, Vec3 p) {
		tp(e, dimId(l), p.x, p.y, p.z);
	}

	public static void tp(Entity e, ServerLevel l, Vec3 p, float yaw, float pitch) {
		cmd(e, "execute in " + dimId(l) + " run tp @s " + num(p.x) + " " + num(p.y) + " " + num(p.z) + " " + num(yaw) + " " + num(pitch));
	}

	// ---------------------------------------------------------------- feedback
	public static void say(ServerPlayer p, String text, ChatFormatting color) {
		p.sendSystemMessage(Component.literal(text).withStyle(color));
	}

	public static void say(ServerPlayer p, String text, int rgb) {
		p.sendSystemMessage(Component.literal(text).withStyle(Style.EMPTY.withColor(rgb)));
	}

	public static void bar(ServerPlayer p, String text, ChatFormatting color) {
		p.displayClientMessage(Component.literal(text).withStyle(color), true);
	}

	public static void broadcast(String text, ChatFormatting color) {
		server.getPlayerList().broadcastSystemMessage(Component.literal(text).withStyle(color), false);
	}

	public static void broadcast(String text, int rgb) {
		server.getPlayerList().broadcastSystemMessage(Component.literal(text).withStyle(Style.EMPTY.withColor(rgb)), false);
	}

	public static void sound(ServerLevel l, Vec3 p, String id, float vol, float pitch) {
		cmdAt(l, p, "playsound " + id + " master @a " + num(p.x) + " " + num(p.y) + " " + num(p.z) + " " + vol + " " + pitch);
	}

	public static void sound(Entity e, String id, float vol, float pitch) {
		sound((ServerLevel) e.level(), e.position(), id, vol, pitch);
	}

	public static void particle(ServerLevel l, Vec3 p, String particle, double dx, double dy, double dz, double speed, int count) {
		cmdAt(l, p, "particle " + particle + " " + num(p.x) + " " + num(p.y) + " " + num(p.z) + " "
			+ num(dx) + " " + num(dy) + " " + num(dz) + " " + num(speed) + " " + count + " force");
	}

	/** Particle that only one player can see. */
	public static void particleFor(ServerPlayer viewer, Vec3 p, String particle, double dx, double dy, double dz, double speed, int count) {
		cmdAt((ServerLevel) viewer.level(), p, "particle " + particle + " " + num(p.x) + " " + num(p.y) + " " + num(p.z) + " "
			+ num(dx) + " " + num(dy) + " " + num(dz) + " " + num(speed) + " " + count + " force " + viewer.getName().getString());
	}

	/** Give a status effect. seconds < 0 = infinite. Particles hidden. */
	public static void effect(Entity e, String effect, int seconds, int amplifier) {
		String d = seconds < 0 ? "infinite" : String.valueOf(Math.max(1, seconds));
		cmd(e, "effect give @s minecraft:" + effect + " " + d + " " + amplifier + " true");
	}

	public static void clearEffect(Entity e, String effect) {
		cmd(e, "effect clear @s minecraft:" + effect);
	}

	// ---------------------------------------------------------------- players
	public static List<ServerPlayer> players() {
		return server.getPlayerList().getPlayers();
	}

	public static ServerPlayer player(java.util.UUID id) {
		return server.getPlayerList().getPlayer(id);
	}

	public static ServerPlayer playerByName(String name) {
		return server.getPlayerList().getPlayerByName(name);
	}

	public static String name(ServerPlayer p) {
		return p.getName().getString();
	}

	public static boolean sneaking(ServerPlayer p) {
		return p.isShiftKeyDown();
	}

	public static long now() {
		return System.currentTimeMillis();
	}
}
