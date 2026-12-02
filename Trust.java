package dev.wispsmp;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;

/** /wisp trust: players you trust aren't affected when you use your items. */
public final class Trust {
	public static final String[] ITEMS = {"dilation", "snorlax", "silhouette", "division", "port", "index", "restrictor", "egg", "book", "buttons"};

	private Trust() {}

	public static boolean disabled(String item) {
		if (Data.d.trustDisabled.contains("all") || Data.d.trustDisabled.contains(item)) return true;
		List<String> cfg = Cfg.list("trust.disabled-items");
		return cfg.contains("all") || cfg.contains(item);
	}

	public static boolean trusts(ServerPlayer owner, Entity target, String item) {
		if (!(target instanceof ServerPlayer t) || disabled(item)) return false;
		Map<String, List<String>> m = Data.d.trust.get(owner.getUUID().toString());
		if (m == null) return false;
		String id = t.getUUID().toString();
		List<String> a = m.get("all");
		List<String> b = m.get(item);
		return (a != null && a.contains(id)) || (b != null && b.contains(id));
	}

	public static void add(ServerPlayer owner, ServerPlayer target, String item) {
		Map<String, List<String>> m = Data.d.trust.computeIfAbsent(owner.getUUID().toString(), k -> new java.util.HashMap<>());
		List<String> l = m.computeIfAbsent(item, k -> new ArrayList<>());
		if (!l.contains(target.getUUID().toString())) l.add(target.getUUID().toString());
		Data.markDirty();
	}

	public static void remove(ServerPlayer owner, ServerPlayer target, String item) {
		Map<String, List<String>> m = Data.d.trust.get(owner.getUUID().toString());
		if (m == null) return;
		if (item.equals("all")) {
			for (List<String> l : m.values()) l.remove(target.getUUID().toString());
		} else {
			List<String> l = m.get(item);
			if (l != null) l.remove(target.getUUID().toString());
		}
		Data.markDirty();
	}

	public static List<String> list(ServerPlayer owner) {
		List<String> out = new ArrayList<>();
		Map<String, List<String>> m = Data.d.trust.get(owner.getUUID().toString());
		if (m == null) return out;
		for (Map.Entry<String, List<String>> en : m.entrySet()) {
			for (String u : en.getValue()) {
				ServerPlayer p = Fx.player(java.util.UUID.fromString(u));
				String n = p != null ? Fx.name(p) : u.substring(0, 8);
				out.add(n + " : " + en.getKey());
			}
		}
		return out;
	}
}
