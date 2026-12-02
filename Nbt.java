package dev.wispsmp;

import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.GZIPInputStream;

/** Tiny NBT reader (no Minecraft classes) used to read spawn points out of the portal worlds' level.dat. */
public final class Nbt {
	private Nbt() {}

	public static Map<String, Object> readGzip(InputStream in) throws IOException {
		try (DataInputStream d = new DataInputStream(new GZIPInputStream(in))) {
			int type = d.readByte();
			if (type != 10) return new HashMap<>();
			d.readUTF();
			return compound(d);
		}
	}

	private static Map<String, Object> compound(DataInputStream d) throws IOException {
		Map<String, Object> m = new HashMap<>();
		while (true) {
			int t = d.readByte();
			if (t == 0) return m;
			String name = d.readUTF();
			m.put(name, value(d, t));
		}
	}

	private static Object value(DataInputStream d, int t) throws IOException {
		switch (t) {
			case 1: return d.readByte();
			case 2: return d.readShort();
			case 3: return d.readInt();
			case 4: return d.readLong();
			case 5: return d.readFloat();
			case 6: return d.readDouble();
			case 7: {
				int n = d.readInt();
				d.skipNBytes(n);
				return null;
			}
			case 8: return d.readUTF();
			case 9: {
				int et = d.readByte();
				int n = d.readInt();
				List<Object> l = new ArrayList<>();
				for (int i = 0; i < n; i++) l.add(value(d, et));
				return l;
			}
			case 10: return compound(d);
			case 11: {
				int n = d.readInt();
				int[] a = new int[n];
				for (int i = 0; i < n; i++) a[i] = d.readInt();
				return a;
			}
			case 12: {
				int n = d.readInt();
				d.skipNBytes(8L * n);
				return null;
			}
			default: throw new IOException("bad nbt tag " + t);
		}
	}

	@SuppressWarnings("unchecked")
	public static Object path(Map<String, Object> root, String... keys) {
		Object cur = root;
		for (String k : keys) {
			if (!(cur instanceof Map)) return null;
			cur = ((Map<String, Object>) cur).get(k);
		}
		return cur;
	}
}
