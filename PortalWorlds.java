package dev.wispsmp;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipInputStream;
import net.minecraft.world.level.storage.LevelResource;

/**
 * The plugin ships five portal worlds (portal-worlds.zip). Put that zip (or the original WispSMP plugin jar)
 * in config/wispsmp/ and the mod copies their regions into <world>/dimensions/wisp/<name>/ at startup,
 * where the dimensions declared in this mod's data pack pick them up.
 */
public final class PortalWorlds {
	private PortalWorlds() {}

	private static Path dimRoot() {
		return Fx.server.getWorldPath(LevelResource.ROOT).resolve("dimensions").resolve("wisp");
	}

	private static InputStream open() throws IOException {
		Path zip = Cfg.dir().resolve("portal-worlds.zip");
		if (Files.exists(zip)) return Files.newInputStream(zip);
		try (var s = Files.list(Cfg.dir())) {
			for (Path p : (Iterable<Path>) s::iterator) {
				if (!p.getFileName().toString().toLowerCase().endsWith(".jar")) continue;
				ZipFile zf = new ZipFile(p.toFile());
				ZipEntry e = zf.getEntry("portal-worlds.zip");
				if (e != null) return zf.getInputStream(e);
				zf.close();
			}
		}
		return null;
	}

	public static void extract() {
		List<String> worlds = Cfg.list("portalwand.worlds");
		boolean missing = false;
		for (String w : worlds) if (!Files.exists(dimRoot().resolve(w).resolve("region"))) missing = true;
		if (!missing) return;
		try (InputStream in = open()) {
			if (in == null) {
				WispMod.LOG.warn("Portal Wand worlds not installed: put portal-worlds.zip (or the original WispSMP jar) in config/wispsmp/ and restart.");
				return;
			}
			try (ZipInputStream z = new ZipInputStream(in)) {
				ZipEntry e;
				while ((e = z.getNextEntry()) != null) {
					if (e.isDirectory()) continue;
					String n = e.getName();
					int i = n.indexOf('/');
					if (i < 0) continue;
					String world = n.substring(0, i), rest = n.substring(i + 1);
					if (!worlds.contains(world)) continue;
					Path base = dimRoot().resolve(world);
					if (rest.equals("level.dat")) {
						writeSpawn(base, z);
					} else if (rest.startsWith("region/") || rest.startsWith("entities/") || rest.startsWith("poi/")) {
						Path out = base.resolve(rest);
						Files.createDirectories(out.getParent());
						Files.copy(z, out, StandardCopyOption.REPLACE_EXISTING);
					}
				}
			}
			WispMod.LOG.info("Portal Wand worlds extracted.");
		} catch (Exception ex) {
			WispMod.LOG.error("Could not extract portal worlds", ex);
		}
	}

	private static void writeSpawn(Path base, InputStream in) throws IOException {
		byte[] raw = in.readAllBytes();
		Map<String, Object> root = Nbt.readGzip(new java.io.ByteArrayInputStream(raw));
		int x = 0, y = 80, z = 0;
		Object sx = Nbt.path(root, "Data", "SpawnX");
		if (sx instanceof Integer) {
			x = (Integer) sx;
			y = (Integer) Nbt.path(root, "Data", "SpawnY");
			z = (Integer) Nbt.path(root, "Data", "SpawnZ");
		} else {
			Object pos = Nbt.path(root, "Data", "spawn", "pos");
			if (pos instanceof int[] a && a.length == 3) {
				x = a[0];
				y = a[1];
				z = a[2];
			}
		}
		Files.createDirectories(base);
		Files.writeString(base.resolve("wisp-spawn.txt"), x + " " + y + " " + z);
	}

	public static int[] spawn(String world) {
		try {
			String[] p = Files.readString(dimRoot().resolve(world).resolve("wisp-spawn.txt")).trim().split(" ");
			return new int[] {Integer.parseInt(p[0]), Integer.parseInt(p[1]), Integer.parseInt(p[2])};
		} catch (Exception e) {
			return new int[] {0, 80, 0};
		}
	}
}
