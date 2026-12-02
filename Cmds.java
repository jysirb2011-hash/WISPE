package dev.wispsmp;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;

/** All the plugin's commands. Item commands are admin-only; /wispbook, /wisp trust and /infinite leave are for everyone. */
public final class Cmds {
	private Cmds() {}

	private static int ok(CommandSourceStack s, String msg) {
		s.sendSuccess(() -> Component.literal(msg), false);
		return 1;
	}

	private static int fail(CommandSourceStack s, String msg) {
		s.sendFailure(Component.literal(msg));
		return 0;
	}

	/** Give one of the plugin's items (special-casing the ones that need data). */
	public static void give(ServerPlayer t, String key) {
		switch (key) {
			case "port" -> Port.give(t);
			case "tpbutton" -> {
				var b = t.blockPosition();
				Ids.give(t, Ids.tpButtonSpec(Fx.dimId(t), b.getX(), b.getY(), b.getZ()), 1);
			}
			case "book" -> Book.give(t, 1);
			case "book2" -> Book.give(t, 2);
			default -> Ids.give(t, key);
		}
	}

	private static void reg(CommandDispatcher<CommandSourceStack> d, String name, String key) {
		d.register(Commands.literal(name).requires(Perm::admin)
			.executes(c -> {
				give(c.getSource().getPlayerOrException(), key);
				return 1;
			})
			.then(Commands.argument("player", EntityArgument.player()).executes(c -> {
				ServerPlayer t = EntityArgument.getPlayer(c, "player");
				give(t, key);
				return ok(c.getSource(), "Gave " + name + " to " + Fx.name(t));
			})));
	}

	private static final String[][] LIST = {
		{"division", "Division"}, {"thing1", "Thing 1"}, {"thing2", "Thing 2"}, {"sword_iron", "Iron Guard"}, {"sword_diamond", "Diamond Gale"},
		{"sword_netherite", "Netherite Fury"}, {"snorlax", "Snorlax"}, {"dilation", "Dilation"}, {"finder", "Player Finder"}, {"potion_resistance", "Resistance 99"},
		{"potion_luck", "Luck"}, {"restrictor", "Restrictor"}, {"restrictor_upgraded", "Upgraded Restrictor"}, {"egg", "Dragon Egg (Scaling)"}, {"port", "Port"},
		{"tpbutton", "TP Button"}, {"levbutton", "Levitation Button"}, {"silhouette", "Silhouette"}, {"index", "Index"}, {"eye", "Eye of Revival"},
		{"book", "Book o' Knowledge"}, {"book2", "Second Gen Book"}, {"fractured", "Fractured"}, {"lumber", "Lumber"}, {"burrow", "Burrow"}, {"ticket", "One Way Ticket"},
		{"portalwand", "Portal Wand"}};
	private static final Item[] ICONS = {Items.FISHING_ROD, Items.BLAZE_ROD, Items.AMETHYST_SHARD, Items.IRON_SWORD, Items.DIAMOND_SWORD, Items.NETHERITE_SWORD, Items.SNOWBALL,
		Items.CLOCK, Items.COMPASS, Items.SPLASH_POTION, Items.SPLASH_POTION, Items.COMPARATOR, Items.COMPARATOR, Items.DRAGON_EGG, Items.WITHER_ROSE, Items.OAK_BUTTON,
		Items.OAK_BUTTON, Items.NETHERITE_CHESTPLATE, Items.BLACK_BUNDLE, Items.ENDER_EYE, Items.WRITTEN_BOOK, Items.WRITTEN_BOOK, Items.NETHERITE_PICKAXE, Items.NETHERITE_AXE,
		Items.NETHERITE_SHOVEL, Items.ALLIUM, Items.BREEZE_ROD};

	private static int itemsGui(CommandSourceStack s) throws CommandSyntaxException {
		ServerPlayer p = s.getPlayerOrException();
		Gui.Builder b = new Gui.Builder("Wisp SMP items", 4);
		for (int i = 0; i < LIST.length; i++) {
			final String key = LIST[i][0];
			b.set(i, Gui.icon(ICONS[i], LIST[i][1], ChatFormatting.YELLOW, "Click to take it."), (pl, btn, type) -> give(pl, key));
		}
		b.open(p);
		return 1;
	}

	public static void register(CommandDispatcher<CommandSourceStack> d) {
		d.register(Commands.literal("items").requires(Perm::admin).executes(c -> itemsGui(c.getSource())));
		reg(d, "division", "division");
		reg(d, "finder", "finder");
		reg(d, "port", "port");
		reg(d, "tpbutton", "tpbutton");
		reg(d, "levbutton", "levbutton");
		reg(d, "silhouette", "silhouette");
		reg(d, "index", "index");
		reg(d, "portalwand", "portalwand");
		reg(d, "bookofknowledge", "book");
		reg(d, "secondgenbook", "book2");

		d.register(Commands.literal("thing").requires(Perm::admin)
			.then(Commands.argument("which", IntegerArgumentType.integer(1, 2)).executes(c -> {
				give(c.getSource().getPlayerOrException(), "thing" + IntegerArgumentType.getInteger(c, "which"));
				return 1;
			}).then(Commands.argument("player", EntityArgument.player()).executes(c -> {
				give(EntityArgument.getPlayer(c, "player"), "thing" + IntegerArgumentType.getInteger(c, "which"));
				return 1;
			}))));

		d.register(Commands.literal("swords").requires(Perm::admin)
			.then(Commands.argument("which", StringArgumentType.word()).executes(c -> {
				give(c.getSource().getPlayerOrException(), "sword_" + StringArgumentType.getString(c, "which"));
				return 1;
			}).then(Commands.argument("player", EntityArgument.player()).executes(c -> {
				give(EntityArgument.getPlayer(c, "player"), "sword_" + StringArgumentType.getString(c, "which"));
				return 1;
			}))));

		d.register(Commands.literal("snorlax").requires(Perm::admin)
			.executes(c -> {
				Ids.give(c.getSource().getPlayerOrException(), Ids.spec("snorlax"), 16);
				return 1;
			})
			.then(Commands.argument("player", EntityArgument.player()).executes(c -> {
				Ids.give(EntityArgument.getPlayer(c, "player"), Ids.spec("snorlax"), 16);
				return 1;
			}).then(Commands.argument("amount", IntegerArgumentType.integer(1, 64)).executes(c -> {
				Ids.give(EntityArgument.getPlayer(c, "player"), Ids.spec("snorlax"), IntegerArgumentType.getInteger(c, "amount"));
				return 1;
			}))));

		d.register(Commands.literal("dilation").requires(Perm::admin)
			.executes(c -> {
				give(c.getSource().getPlayerOrException(), "dilation");
				return 1;
			})
			.then(Commands.literal("cooldown").then(Commands.argument("seconds", IntegerArgumentType.integer(0)).executes(c -> {
				Cfg.set("dilation.cooldown-seconds", new com.google.gson.JsonPrimitive(IntegerArgumentType.getInteger(c, "seconds")));
				Cfg.save();
				return ok(c.getSource(), "Dilation cooldown set.");
			})))
			.then(Commands.argument("player", EntityArgument.player()).executes(c -> {
				give(EntityArgument.getPlayer(c, "player"), "dilation");
				return 1;
			})));

		d.register(Commands.literal("wisppotion").requires(Perm::admin)
			.then(Commands.argument("which", StringArgumentType.word()).executes(c -> {
				Ids.give(c.getSource().getPlayerOrException(), Ids.spec("potion_" + StringArgumentType.getString(c, "which")), 1);
				return 1;
			}).then(Commands.argument("player", EntityArgument.player()).executes(c -> {
				Ids.give(EntityArgument.getPlayer(c, "player"), Ids.spec("potion_" + StringArgumentType.getString(c, "which")), 1);
				return 1;
			}))));

		// ------------------------------------------------------------ restrictor
		d.register(Commands.literal("restrictor").requires(Perm::admin)
			.then(Commands.literal("give")
				.executes(c -> {
					give(c.getSource().getPlayerOrException(), "restrictor");
					return 1;
				})
				.then(Commands.literal("upgraded").executes(c -> {
					give(c.getSource().getPlayerOrException(), "restrictor_upgraded");
					return 1;
				}))
				.then(Commands.argument("player", EntityArgument.player()).executes(c -> {
					give(EntityArgument.getPlayer(c, "player"), "restrictor");
					return 1;
				})))
			.then(Commands.literal("clear")
				.executes(c -> {
					Restrictor.clearAll();
					return ok(c.getSource(), "Cleared every restriction.");
				})
				.then(Commands.argument("player", EntityArgument.player()).executes(c -> {
					Restrictor.clearPlayer(EntityArgument.getPlayer(c, "player"));
					return ok(c.getSource(), "Cleared that player's restrictions.");
				})))
			.then(Commands.literal("list").executes(c -> {
				for (String l : Restrictor.describe()) ok(c.getSource(), l);
				return 1;
			}))
			.then(Commands.literal("timer")
				.then(Commands.literal("off").executes(c -> {
					Cfg.set("restrictor.timer.enabled", new com.google.gson.JsonPrimitive(false));
					return ok(c.getSource(), "Restrictor timer off (permanent).");
				}))
				.then(Commands.argument("seconds", IntegerArgumentType.integer(1)).executes(c -> {
					Cfg.set("restrictor.timer.enabled", new com.google.gson.JsonPrimitive(true));
					Cfg.set("restrictor.timer.seconds", new com.google.gson.JsonPrimitive(IntegerArgumentType.getInteger(c, "seconds")));
					return ok(c.getSource(), "New restrictions will expire after that many seconds.");
				})))
			.then(Commands.literal("global")
				.executes(c -> {
					for (String g : Data.d.globals) ok(c.getSource(), "GLOBAL " + g.substring(g.indexOf('|') + 1));
					return 1;
				})
				.then(Commands.literal("clear").executes(c -> {
					Data.d.globals.clear();
					Data.markDirty();
					return ok(c.getSource(), "Global restrictions lifted.");
				})))
			.then(Commands.literal("ritual")
				.executes(c -> {
					RPedestal.summon(c.getSource().getPlayerOrException());
					return 1;
				})
				.then(Commands.literal("remove").executes(c -> {
					RPedestal.remove(c.getSource().getPlayerOrException());
					return 1;
				}))
				.then(Commands.literal("explode").executes(c -> {
					RPedestal.explodeNearest(c.getSource().getPlayerOrException());
					return 1;
				}))));

		// ------------------------------------------------------------ egg
		d.register(Commands.literal("scaling").requires(Perm::admin)
			.executes(c -> {
				Egg.open(c.getSource().getPlayerOrException());
				return 1;
			})
			.then(Commands.literal("give").executes(c -> {
				give(c.getSource().getPlayerOrException(), "egg");
				return 1;
			}).then(Commands.argument("player", EntityArgument.player()).executes(c -> {
				give(EntityArgument.getPlayer(c, "player"), "egg");
				return 1;
			})))
			.then(Commands.literal("reset").then(Commands.argument("player", EntityArgument.player()).executes(c -> {
				Egg.resetAll(EntityArgument.getPlayer(c, "player"));
				return ok(c.getSource(), "Stats reset.");
			})))
			.then(Commands.literal("reload").executes(c -> {
				Cfg.load();
				return ok(c.getSource(), "Config reloaded.");
			})));
		// players with the Egg can open the menu with /scaling too
		d.register(Commands.literal("eggmenu").executes(c -> {
			Egg.open(c.getSource().getPlayerOrException());
			return 1;
		}));

		// ------------------------------------------------------------ book
		d.register(Commands.literal("wispbook").then(Commands.argument("action", StringArgumentType.word()).executes(c -> {
			Book.action(c.getSource().getPlayerOrException(), StringArgumentType.getString(c, "action"));
			return 1;
		})));

		// ------------------------------------------------------------ infinite
		d.register(Commands.literal("infinite")
			.then(Commands.literal("leave").executes(c -> {
				Infinite.leave(c.getSource().getPlayerOrException());
				return 1;
			}))
			.then(Commands.literal("roster").executes(c -> {
				Infinite.roster(c.getSource().getPlayerOrException());
				return 1;
			}))
			.then(Commands.literal("enter").requires(Perm::admin)
				.executes(c -> {
					Infinite.enter(c.getSource().getPlayerOrException());
					return 1;
				})
				.then(Commands.argument("player", EntityArgument.player()).executes(c -> {
					Infinite.enter(EntityArgument.getPlayer(c, "player"));
					return 1;
				})))
			.then(Commands.literal("ticket").requires(Perm::admin)
				.executes(c -> {
					give(c.getSource().getPlayerOrException(), "ticket");
					return 1;
				})
				.then(Commands.argument("player", EntityArgument.player()).executes(c -> {
					give(EntityArgument.getPlayer(c, "player"), "ticket");
					return 1;
				}))));

		// ------------------------------------------------------------ ritual & pedestals
		d.register(Commands.literal("ritual").requires(Perm::admin)
			.executes(c -> {
				Ritual.start(c.getSource().getPlayerOrException(), 0);
				return 1;
			})
			.then(Commands.literal("remove").executes(c -> {
				Ritual.removeNear(c.getSource().getPlayerOrException());
				return 1;
			}))
			.then(Commands.literal("reset-rares").executes(c -> {
				Ritual.resetRares();
				return ok(c.getSource(), "Rare ritual rewards can come out again.");
			}))
			.then(Commands.argument("seconds", IntegerArgumentType.integer(1)).executes(c -> {
				Ritual.start(c.getSource().getPlayerOrException(), IntegerArgumentType.getInteger(c, "seconds"));
				return 1;
			})));

		d.register(Commands.literal("pedestal").requires(Perm::admin)
			.then(Commands.literal("summon").executes(c -> {
				Pedestals.summon(c.getSource().getPlayerOrException());
				return 1;
			}))
			.then(Commands.literal("remove").executes(c -> {
				Pedestals.remove(c.getSource().getPlayerOrException());
				return 1;
			})));

		// ------------------------------------------------------------ lives
		d.register(Commands.literal("lives").requires(Perm::admin)
			.then(Commands.literal("on").executes(c -> {
				Cfg.set("lives.enabled", new com.google.gson.JsonPrimitive(true));
				Lives.setup();
				return ok(c.getSource(), "Lives system ON.");
			}))
			.then(Commands.literal("off").executes(c -> {
				Cfg.set("lives.enabled", new com.google.gson.JsonPrimitive(false));
				Fx.cmd("gamerule show_death_messages true");
				return ok(c.getSource(), "Lives system OFF.");
			}))
			.then(Commands.literal("ban").executes(c -> {
				Cfg.set("lives.use-ban-system", new com.google.gson.JsonPrimitive(true));
				return ok(c.getSource(), "Out-of-lives players are now banned.");
			}))
			.then(Commands.literal("spectator").executes(c -> {
				Cfg.set("lives.use-ban-system", new com.google.gson.JsonPrimitive(false));
				return ok(c.getSource(), "Out-of-lives players become spectators.");
			})));
		d.register(Commands.literal("revive").requires(Perm::admin)
			.then(Commands.argument("name", StringArgumentType.word()).executes(c -> {
				String n = StringArgumentType.getString(c, "name");
				return Lives.revive(n) ? ok(c.getSource(), "Revived " + n) : fail(c.getSource(), n + " isn't eliminated.");
			})));
		d.register(Commands.literal("heartlock").requires(Perm::admin)
			.then(Commands.argument("player", EntityArgument.player()).executes(c -> {
				ServerPlayer t = EntityArgument.getPlayer(c, "player");
				Data.Lives l = Lives.get(t);
				l.heartlock = !l.heartlock;
				Data.markDirty();
				return ok(c.getSource(), Fx.name(t) + (l.heartlock ? " is heart-locked (can't lose lives)." : " is no longer heart-locked."));
			})));
		d.register(Commands.literal("hearts").requires(Perm::admin)
			.then(Commands.argument("name", StringArgumentType.word()).executes(c -> {
				String uid = Lives.uuidByName(StringArgumentType.getString(c, "name"));
				if (uid == null) return fail(c.getSource(), "Unknown player.");
				return ok(c.getSource(), StringArgumentType.getString(c, "name") + " has " + Data.d.lives.get(uid).lives + " lives.");
			}).then(Commands.argument("amount", IntegerArgumentType.integer(0)).executes(c -> {
				Lives.setLives(StringArgumentType.getString(c, "name"), IntegerArgumentType.getInteger(c, "amount"));
				return ok(c.getSource(), "Lives updated.");
			}))));
		d.register(Commands.literal("revivaleye").requires(Perm::admin)
			.executes(c -> {
				give(c.getSource().getPlayerOrException(), "eye");
				return 1;
			})
			.then(Commands.argument("player", EntityArgument.player()).executes(c -> {
				give(EntityArgument.getPlayer(c, "player"), "eye");
				return 1;
			}).then(Commands.argument("revives", IntegerArgumentType.integer(1, 20)).executes(c -> {
				String spec = Ids.spec("eye").replace("revives:1", "revives:" + IntegerArgumentType.getInteger(c, "revives"));
				Ids.give(EntityArgument.getPlayer(c, "player"), spec, 1);
				return 1;
			}))));

		// ------------------------------------------------------------ /wisp
		d.register(Commands.literal("wisp")
			.then(Commands.literal("trust")
				.then(Commands.literal("add").then(Commands.argument("player", EntityArgument.player()).executes(c -> trust(c.getSource(), EntityArgument.getPlayer(c, "player"), "all", true))
					.then(Commands.argument("item", StringArgumentType.word()).suggests((c, b) -> {
						for (String i : Trust.ITEMS) b.suggest(i);
						b.suggest("all");
						return b.buildFuture();
					}).executes(c -> trust(c.getSource(), EntityArgument.getPlayer(c, "player"), StringArgumentType.getString(c, "item"), true)))))
				.then(Commands.literal("remove").then(Commands.argument("player", EntityArgument.player()).executes(c -> trust(c.getSource(), EntityArgument.getPlayer(c, "player"), "all", false))
					.then(Commands.argument("item", StringArgumentType.word()).executes(c -> trust(c.getSource(), EntityArgument.getPlayer(c, "player"), StringArgumentType.getString(c, "item"), false)))))
				.then(Commands.literal("list").executes(c -> {
					ServerPlayer p = c.getSource().getPlayerOrException();
					var l = Trust.list(p);
					if (l.isEmpty()) return ok(c.getSource(), "You trust nobody.");
					for (String s : l) ok(c.getSource(), s);
					return 1;
				})))
			.then(Commands.literal("reload").requires(Perm::admin).executes(c -> {
				Cfg.load();
				return ok(c.getSource(), "Config reloaded.");
			}))
			.then(Commands.literal("free").requires(Perm::admin).then(Commands.argument("player", EntityArgument.player()).executes(c -> {
				Port.free(EntityArgument.getPlayer(c, "player"));
				return 1;
			})))
			.then(Commands.literal("worldtp").requires(Perm::admin).then(Commands.argument("world", StringArgumentType.word()).executes(c -> worldtp(c.getSource(), c.getSource().getPlayerOrException(), StringArgumentType.getString(c, "world")))
				.then(Commands.argument("player", EntityArgument.player()).executes(c -> worldtp(c.getSource(), EntityArgument.getPlayer(c, "player"), StringArgumentType.getString(c, "world")))))));
	}

	private static int trust(CommandSourceStack s, ServerPlayer target, String item, boolean add) throws CommandSyntaxException {
		ServerPlayer me = s.getPlayerOrException();
		if (add) Trust.add(me, target, item);
		else Trust.remove(me, target, item);
		return ok(s, (add ? "Now trusting " : "No longer trusting ") + Fx.name(target) + (item.equals("all") ? "." : " for " + item + "."));
	}

	private static int worldtp(CommandSourceStack s, ServerPlayer p, String world) {
		ServerLevel l = Fx.level(world.contains(":") ? world : (world.equals("world") ? "minecraft:overworld" : "wisp:" + world));
		if (l == null) l = Fx.level("minecraft:" + world);
		if (l == null) return fail(s, "No such world: " + world);
		int[] sp = world.startsWith("portal_") ? PortalWorlds.spawn(world) : new int[] {0, 100, 0};
		Fx.tp(p, Fx.dimId(l), sp[0] + 0.5, sp[1], sp[2] + 0.5);
		return ok(s, "Teleported to " + world);
	}
}
