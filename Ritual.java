package dev.wispsmp;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.phys.Vec3;

/** Command Block Ritual: a floating block spins, blows up in a + and leaves a command block that gives random things. */
public final class Ritual {
	private static final class Active {
		String dim, tag;
		Vec3 pos;
		int ticks, total, stage;
	}

	private static final String[] BLOCKS = {"command_block", "chain_command_block", "repeating_command_block", "barrier", "bedrock", "structure_block", "jigsaw",
		"light", "structure_void", "spawner", "vault", "trial_spawner", "reinforced_deepslate", "budding_amethyst", "chorus_plant", "end_portal_frame",
		"farmland", "infested_stone", "infested_cobblestone", "infested_deepslate", "petrified_oak_slab"};
	private static final List<Active> active = new ArrayList<>();
	private static final Map<String, Boolean> wasPowered = new HashMap<>();

	private Ritual() {}

	public static void start(ServerPlayer p, int seconds) {
		Active a = new Active();
		a.dim = Fx.dimId(p);
		a.pos = new Vec3(Math.floor(p.getX()) + 0.5, Math.floor(p.getY()), Math.floor(p.getZ()) + 0.5);
		a.total = (seconds > 0 ? seconds : Cfg.i("ritual.ritual-seconds", 180)) * 20;
		a.tag = "wisp_ritual_" + System.nanoTime();
		active.add(a);
		ServerLevel l = (ServerLevel) p.level();
		Fx.cmdAt(l, a.pos, "summon minecraft:block_display " + Fx.num(a.pos.x - 0.5) + " " + Fx.num(a.pos.y + 1.5) + " " + Fx.num(a.pos.z - 0.5)
			+ " {Tags:[\"" + a.tag + "\"],block_state:{Name:\"minecraft:command_block\"}}");
		Fx.sound(l, a.pos, "minecraft:entity.wither.spawn", 1f, 1f);
		Fx.say(p, "A ritual begins. Stay clear for " + (a.total / 20) + " seconds.", ChatFormatting.DARK_RED);
	}

	public static void removeNear(ServerPlayer p) {
		for (Active a : new ArrayList<>(active)) {
			if (a.dim.equals(Fx.dimId(p)) && a.pos.distanceTo(p.position()) < 12) {
				ServerLevel l = Fx.level(a.dim);
				if (l != null) Fx.cmdAt(l, a.pos, "kill @e[type=minecraft:block_display,tag=" + a.tag + "]");
				active.remove(a);
			}
		}
	}

	public static void tick(long t) {
		for (Active a : new ArrayList<>(active)) {
			ServerLevel l = Fx.level(a.dim);
			if (l == null) {
				active.remove(a);
				continue;
			}
			a.ticks++;
			if (a.stage == 0) {
				if (a.ticks % 10 == 0) spin(l, a);
				if (a.ticks % 5 == 0) {
					redDust(l, a.pos.add(0, 2.0, 0));
					Fx.particle(l, a.pos.add(0, 2.0, 0), "minecraft:crimson_spore", 0.6, 0.6, 0.6, 0.02, 8);
				}
				if (a.ticks >= a.total) explode(l, a);
			} else if (a.stage == 1 && a.ticks >= a.total + 10) {
				BlockPos b = BlockPos.containing(a.pos.x, a.pos.y + 1.5, a.pos.z);
				Fx.cmdAt(l, a.pos, "setblock " + b.getX() + " " + b.getY() + " " + b.getZ() + " minecraft:command_block");
				Data.d.ritualBlocks.add(new Data.Loc(a.dim, b.getX(), b.getY(), b.getZ()));
				Data.markDirty();
				active.remove(a);
			}
		}
		for (Data.Loc c : new ArrayList<>(Data.d.ritualBlocks)) {
			ServerLevel l = Fx.level(c.dim);
			if (l == null) continue;
			BlockPos pos = new BlockPos(c.x, c.y, c.z);
			if (!l.getBlockState(pos).is(net.minecraft.world.level.block.Blocks.COMMAND_BLOCK)) {
				Data.d.ritualBlocks.remove(c);
				Data.markDirty();
				continue;
			}
			String k = c.dim + c.x + "," + c.y + "," + c.z;
			boolean on = l.hasNeighborSignal(pos);
			boolean was = wasPowered.getOrDefault(k, false);
			wasPowered.put(k, on);
			if (on && !was) use(l, pos);
		}
	}

	private static void redDust(ServerLevel l, Vec3 p) {
		String cmd = "particle minecraft:dust{color:[1.0,0.0,0.0],scale:1.0} " + Fx.num(p.x) + " " + Fx.num(p.y) + " " + Fx.num(p.z) + " 0.6 0.6 0.6 0 10 force";
		Fx.cmdAt(l, p, cmd);
	}

	private static void spin(ServerLevel l, Active a) {
		int idx = (a.ticks / 10) % BLOCKS.length;
		double ang = Math.toRadians((a.ticks * 9) % 360);
		double s = Math.sin(ang / 2), c = Math.cos(ang / 2);
		double tx = 0.5 - 0.5 * (Math.cos(ang) + Math.sin(ang)), tz = 0.5 - 0.5 * (Math.cos(ang) - Math.sin(ang));
		Fx.cmdAt(l, a.pos, "data merge entity @e[type=minecraft:block_display,tag=" + a.tag + ",limit=1] {block_state:{Name:\"minecraft:" + BLOCKS[idx]
			+ "\"},start_interpolation:0,interpolation_duration:10,transformation:{left_rotation:[0f," + Fx.num(s) + "f,0f," + Fx.num(c) + "f],right_rotation:[0f,0f,0f,1f],scale:[1f,1f,1f],translation:["
			+ Fx.num(tx) + "f,0f," + Fx.num(tz) + "f]}}");
	}

	private static void blast(ServerLevel l, double x, double y, double z) {
		int radius = Math.max(1, Math.min(127, Cfg.i("ritual.explosion.power", 16) / 2));
		Fx.cmdAt(l, new Vec3(x, y, z), "summon minecraft:creeper " + Fx.num(x) + " " + Fx.num(y) + " " + Fx.num(z)
			+ " {powered:1b,ExplosionRadius:" + radius + "b,Fuse:0s,ignited:1b,NoAI:1b,Silent:1b,Invulnerable:1b}");
	}

	private static void explode(ServerLevel l, Active a) {
		a.stage = 1;
		Fx.cmdAt(l, a.pos, "kill @e[type=minecraft:block_display,tag=" + a.tag + "]");
		Fx.sound(l, a.pos, "minecraft:entity.generic.explode", 4f, 0.7f);
		double y = a.pos.y + 1;
		blast(l, a.pos.x, y, a.pos.z);
		int arms = Cfg.i("ritual.explosion.arm-blasts", 7), gap = Cfg.i("ritual.explosion.arm-spacing", 7);
		for (int k = 1; k <= arms; k++) {
			blast(l, a.pos.x + k * gap, y, a.pos.z);
			blast(l, a.pos.x - k * gap, y, a.pos.z);
			blast(l, a.pos.x, y, a.pos.z + k * gap);
			blast(l, a.pos.x, y, a.pos.z - k * gap);
		}
	}

	// ------------------------------------------------------------------ the command block
	private static boolean junk(String id) {
		return id.equals("minecraft:air") || id.contains("spawn_egg") || id.contains("command_block") || id.equals("minecraft:barrier") || id.equals("minecraft:bedrock")
			|| id.contains("structure_") || id.equals("minecraft:jigsaw") || id.equals("minecraft:light") || id.equals("minecraft:debug_stick") || id.equals("minecraft:knowledge_book")
			|| id.equals("minecraft:spawner") || id.equals("minecraft:trial_spawner") || id.equals("minecraft:vault") || id.contains("test_") || id.equals("minecraft:reinforced_deepslate")
			|| id.equals("minecraft:petrified_oak_slab") || id.contains("infested") || id.equals("minecraft:budding_amethyst") || id.equals("minecraft:farmland")
			|| id.equals("minecraft:chorus_plant") || id.equals("minecraft:end_portal_frame") || id.contains("potion") && id.contains("lingering") || id.equals("minecraft:written_book")
			|| id.equals("minecraft:player_head") || id.equals("minecraft:dragon_egg");
	}

	private static void use(ServerLevel l, BlockPos pos) {
		ServerPlayer p = null;
		double bd = 16 * 16;
		for (ServerPlayer o : l.players()) {
			double d = o.distanceToSqr(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5);
			if (d < bd) {
				bd = d;
				p = o;
			}
		}
		if (p == null) return;
		long left = Data.left("ritual:" + p.getUUID());
		if (left > 0) {
			Fx.bar(p, "The command block ignores you for " + left + "s.", ChatFormatting.DARK_RED);
			return;
		}
		Data.setCooldown("ritual:" + p.getUUID(), Cfg.i("ritual.cooldown-seconds", 300));
		String[] names = {"stuff", "luck-potions", "kill", "launch", "curse", "nothing", "resistance-potion", "tp-button", "levitation-button", "player-finder"};
		int total = 0;
		for (String n : names) total += Cfg.i("ritual.outcomes." + n, 0);
		int r = Fx.RNG.nextInt(Math.max(1, total));
		String pick = "nothing";
		for (String n : names) {
			r -= Cfg.i("ritual.outcomes." + n, 0);
			if (r < 0) {
				pick = n;
				break;
			}
		}
		outcome(p, pick);
	}

	private static boolean rare(String key) {
		if (Data.d.rares.contains(key)) return false;
		Data.d.rares.add(key);
		Data.markDirty();
		return true;
	}

	public static void resetRares() {
		Data.d.rares.clear();
		Data.markDirty();
	}

	private static void outcome(ServerPlayer p, String o) {
		switch (o) {
			case "stuff" -> stuff(p);
			case "luck-potions" -> {
				int n = 4 + Fx.RNG.nextInt(7);
				Fx.cmd(p, "give @s minecraft:potion[potion_contents={potion:\"minecraft:luck\"}] " + n);
				Fx.say(p, "Luck potions!", ChatFormatting.GREEN);
			}
			case "kill" -> {
				Fx.say(p, "The command block judged you.", ChatFormatting.DARK_RED);
				Fx.cmd(p, "kill @s");
			}
			case "launch" -> {
				Fx.effect(p, "levitation", 4, 60);
				Fx.effect(p, "slow_falling", 40, 0);
				Fx.sound(p, "minecraft:entity.firework_rocket.launch", 1f, 1f);
			}
			case "curse" -> {
				Fx.effect(p, "blindness", 20, 0);
				Fx.effect(p, "slowness", 20, 2);
				Fx.effect(p, "hunger", 20, 2);
				Fx.sound(p, "minecraft:entity.elder_guardian.curse", 1f, 1f);
			}
			case "resistance-potion" -> {
				if (rare("res")) Ids.give(p, "potion_resistance");
				else Fx.say(p, "The command block does nothing.", ChatFormatting.GRAY);
			}
			case "tp-button" -> {
				if (rare("tp")) {
					BlockPos b = p.blockPosition();
					Ids.give(p, Ids.tpButtonSpec(Fx.dimId(p), b.getX(), b.getY(), b.getZ()), 1);
				} else Fx.say(p, "The command block does nothing.", ChatFormatting.GRAY);
			}
			case "levitation-button" -> {
				if (rare("lev")) Ids.give(p, "levbutton");
				else Fx.say(p, "The command block does nothing.", ChatFormatting.GRAY);
			}
			case "player-finder" -> {
				if (rare("fnd")) Ids.give(p, "finder");
				else Fx.say(p, "The command block does nothing.", ChatFormatting.GRAY);
			}
			default -> Fx.say(p, "The command block does nothing.", ChatFormatting.GRAY);
		}
	}

	private static void stuff(ServerPlayer p) {
		List<String> ids = new ArrayList<>();
		for (Item it : BuiltInRegistries.ITEM) {
			String id = BuiltInRegistries.ITEM.getKey(it).toString();
			if (!junk(id)) ids.add(id);
		}
		if (ids.isEmpty()) return;
		int max = Math.max(1, Cfg.i("ritual.loot-max", 1000));
		int count = Math.max(1, Math.min(max, (int) Math.ceil(Math.pow(Fx.RNG.nextDouble(), 4) * max)));
		String id = ids.get(Fx.RNG.nextInt(ids.size()));
		Fx.cmd(p, "give @s " + id + " " + count);
		Fx.say(p, "Something fell out of the command block: " + count + " x " + id.replace("minecraft:", ""), ChatFormatting.GREEN);
	}
}
