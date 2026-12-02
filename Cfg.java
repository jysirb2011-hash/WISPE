package dev.wispsmp;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.fabricmc.loader.api.FabricLoader;

/** config/wispsmp.json: same sections and defaults as the plugin's config.yml. */
public final class Cfg {
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private static JsonObject root = new JsonObject();

	private Cfg() {}

	public static Path dir() {
		Path d = FabricLoader.getInstance().getConfigDir().resolve("wispsmp");
		try {
			Files.createDirectories(d);
		} catch (Exception ignored) {
		}
		return d;
	}

	public static void load() {
		try (InputStream in = Cfg.class.getResourceAsStream("/default-config.json")) {
			root = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
		} catch (Exception e) {
			WispMod.LOG.error("Could not read default config", e);
		}
		Path f = FabricLoader.getInstance().getConfigDir().resolve("wispsmp.json");
		try {
			if (Files.exists(f)) {
				overlay(root, JsonParser.parseString(Files.readString(f)).getAsJsonObject());
			} else {
				Files.writeString(f, GSON.toJson(root));
			}
		} catch (Exception e) {
			WispMod.LOG.error("Could not read config/wispsmp.json, using defaults", e);
		}
	}

	private static void overlay(JsonObject base, JsonObject over) {
		for (Map.Entry<String, JsonElement> en : over.entrySet()) {
			JsonElement cur = base.get(en.getKey());
			if (cur != null && cur.isJsonObject() && en.getValue().isJsonObject()) {
				overlay(cur.getAsJsonObject(), en.getValue().getAsJsonObject());
			} else {
				base.add(en.getKey(), en.getValue());
			}
		}
	}

	public static JsonElement get(String path) {
		JsonElement cur = root;
		for (String part : path.split("\\.")) {
			if (cur == null || !cur.isJsonObject()) return null;
			cur = cur.getAsJsonObject().get(part);
		}
		return cur;
	}

	public static int i(String path, int d) {
		JsonElement e = get(path);
		try {
			return e == null ? d : e.getAsInt();
		} catch (Exception ex) {
			return d;
		}
	}

	public static double d(String path, double d) {
		JsonElement e = get(path);
		try {
			return e == null ? d : e.getAsDouble();
		} catch (Exception ex) {
			return d;
		}
	}

	public static boolean b(String path, boolean d) {
		JsonElement e = get(path);
		try {
			return e == null ? d : e.getAsBoolean();
		} catch (Exception ex) {
			return d;
		}
	}

	public static String s(String path, String d) {
		JsonElement e = get(path);
		try {
			return e == null ? d : e.getAsString();
		} catch (Exception ex) {
			return d;
		}
	}

	public static List<String> list(String path) {
		List<String> out = new ArrayList<>();
		JsonElement e = get(path);
		if (e != null && e.isJsonArray()) {
			for (JsonElement x : e.getAsJsonArray()) out.add(x.getAsString());
		}
		return out;
	}

	public static JsonObject obj(String path) {
		JsonElement e = get(path);
		return e != null && e.isJsonObject() ? e.getAsJsonObject() : new JsonObject();
	}

	/** Change a value at runtime (and keep it for this session). */
	public static void set(String path, JsonElement value) {
		String[] parts = path.split("\\.");
		JsonObject cur = root;
		for (int i = 0; i < parts.length - 1; i++) {
			JsonElement n = cur.get(parts[i]);
			if (n == null || !n.isJsonObject()) {
				n = new JsonObject();
				cur.add(parts[i], n);
			}
			cur = n.getAsJsonObject();
		}
		cur.add(parts[parts.length - 1], value);
	}

	public static void save() {
		try {
			Files.writeString(FabricLoader.getInstance().getConfigDir().resolve("wispsmp.json"), GSON.toJson(root));
		} catch (Exception e) {
			WispMod.LOG.error("Could not save config", e);
		}
	}
}
