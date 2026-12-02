package dev.wispsmp;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.world.level.storage.LevelResource;

/** Everything the mod remembers, saved to <world>/wispsmp.json. */
public final class Data {
	public static class Loc {
		public String dim = "minecraft:overworld";
		public int x, y, z;
		public Loc() {}
		public Loc(String dim, int x, int y, int z) {
			this.dim = dim;
			this.x = x;
			this.y = y;
			this.z = z;
		}
		public boolean same(String d, int px, int py, int pz) {
			return dim.equals(d) && x == px && y == py && z == pz;
		}
	}

	public static class Lives {
		public int lives = -1;
		public boolean heartlock;
		public boolean eliminated;
		public boolean deathBanned;
		public boolean pendingTp;
		public String name = "";
	}

	public static class Restr {
		public int id;
		public String key = "";
		public String label = "";
		public String owner = "";
		public int upgraded;
		/** victim uuid -> expiry (ms since epoch, 0 = never) */
		public Map<String, Long> victims = new HashMap<>();
	}

	public static class PortBlock {
		public Loc loc;
		public String owner = "";
	}

	public static class ButtonBlock {
		public Loc loc;
		public String kind = "";
		public String dim = "minecraft:overworld";
		public int dx, dy, dz;
	}

	public static class Pedestal {
		public Loc loc;
		public Set<String> claimed = new HashSet<>();
	}

	public static class RPed {
		public Loc loc;
		public int rid = -1;
		public int items;
		public boolean armed;
		public int seconds;
		public int total;
		public String tag = "";
	}

	public static class Root {
		public List<RPed> rpeds = new ArrayList<>();
		public Map<String, Map<String, List<String>>> trust = new HashMap<>();
		public Map<String, Long> cooldowns = new HashMap<>();
		public Map<String, Lives> lives = new HashMap<>();
		public Map<String, Restr> restr = new HashMap<>();
		public int nextRid = 1;
		/** global restrictions, "key|label" */
		public List<String> globals = new ArrayList<>();
		public Map<String, Map<String, Double>> egg = new HashMap<>();
		public Map<String, Integer> armed = new HashMap<>();
		public Map<String, Loc> origin = new HashMap<>();
		public Map<String, Loc> gateway = new HashMap<>();
		public List<PortBlock> ports = new ArrayList<>();
		public List<ButtonBlock> buttons = new ArrayList<>();
		public List<Pedestal> pedestals = new ArrayList<>();
		public List<Loc> ritualBlocks = new ArrayList<>();
		public Set<String> rares = new HashSet<>();
		public Set<String> ticketUsed = new HashSet<>();
		public Map<String, int[]> wand = new HashMap<>();
		public Set<String> voided = new HashSet<>();
		public Set<String> infiniteLayerBuilt = new HashSet<>();
		public List<Loc> infinitePortals = new ArrayList<>();
		public List<String> infinitePortalDest = new ArrayList<>();
		public Set<String> trustDisabled = new HashSet<>();
		public int nextPedestalId = 1;
	}

	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	public static Root d = new Root();
	private static Path file;
	private static boolean dirty;

	private Data() {}

	public static void load() {
		file = Fx.server.getWorldPath(LevelResource.ROOT).resolve("wispsmp.json");
		try {
			if (Files.exists(file)) {
				Root r = GSON.fromJson(Files.readString(file), Root.class);
				if (r != null) d = r;
			}
		} catch (Exception e) {
			WispMod.LOG.error("Could not read wispsmp.json, starting fresh", e);
		}
	}

	public static void markDirty() {
		dirty = true;
	}

	public static void save() {
		if (file == null) return;
		try {
			Files.writeString(file, GSON.toJson(d));
			dirty = false;
		} catch (Exception e) {
			WispMod.LOG.error("Could not save wispsmp.json", e);
		}
	}

	public static void saveIfDirty() {
		if (dirty) save();
	}

	// ---------------------------------------------------------------- cooldowns (wall clock, survive restarts)
	public static long left(String key) {
		Long until = d.cooldowns.get(key);
		if (until == null) return 0;
		long l = (until - Fx.now() + 999) / 1000;
		return Math.max(0, l);
	}

	public static boolean ready(String key) {
		return left(key) <= 0;
	}

	public static void setCooldown(String key, long seconds) {
		if (seconds <= 0) {
			d.cooldowns.remove(key);
		} else {
			d.cooldowns.put(key, Fx.now() + seconds * 1000L);
		}
		markDirty();
	}

	public static Lives lives(java.util.UUID id) {
		return d.lives.computeIfAbsent(id.toString(), k -> new Lives());
	}
}
