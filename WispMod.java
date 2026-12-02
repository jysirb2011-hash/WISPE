package dev.wispsmp;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerChunkEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.AttackBlockCallback;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Wisp SMP for Fabric 1.21.11 - a server-side remake of the WispSMP plugin (by Echovant).
 * Vanilla clients can join: items are vanilla items with custom data, menus are chest menus.
 */
public class WispMod implements ModInitializer {
	public static final Logger LOG = LoggerFactory.getLogger("wispsmp");
	private static long tick = 0;

	@Override
	public void onInitialize() {
		Cfg.load();
		Pedestals.load();

		ServerLifecycleEvents.SERVER_STARTING.register(server -> {
			Fx.server = server;
			Data.load();
			PortalWorlds.extract();
		});
		ServerLifecycleEvents.SERVER_STARTED.register(server -> Lives.setup());
		ServerLifecycleEvents.SERVER_STOPPING.register(server -> {
			Index.flush();
			Snorlax.clearAll();
			Data.save();
		});

		CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) -> Cmds.register(dispatcher));

		ServerTickEvents.END_SERVER_TICK.register(server -> {
			tick++;
			Swords.tick(tick);
			Thing.tick();
			Snorlax.tick();
			Dilation.tick();
			Finder.tick(tick);
			Restrictor.tick(tick);
			RPedestal.tick(tick);
			Egg.tick(tick);
			Port.tick(tick);
			Port.voidTick(tick);
			Buttons.tick(tick);
			Silhouette.tick(tick);
			Index.tick(tick);
			Book.tick(tick);
			Infinite.tick(tick);
			Ritual.tick(tick);
			PortalWand.tick(tick);
			Pedestals.tick(tick);
			if (tick % 600 == 0) Data.saveIfDirty();
		});

		ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
			ServerPlayer p = handler.getPlayer();
			Egg.forget(p);
			Lives.onJoin(p);
		});
		ServerPlayerEvents.AFTER_RESPAWN.register((oldPlayer, newPlayer, alive) -> {
			Lives.onRespawn(newPlayer);
			Egg.forget(newPlayer);
		});

		// ------------------------------------------------------------ right-click with an item
		UseItemCallback.EVENT.register((player, level, hand) -> {
			if (level.isClientSide() || !(player instanceof ServerPlayer p)) return InteractionResult.PASS;
			ItemStack st = p.getItemInHand(hand);
			if (Restrictor.deny(p, st)) return InteractionResult.FAIL;
			switch (Ids.of(st)) {
				case "division":
					return Division.onUse(p) ? InteractionResult.SUCCESS : InteractionResult.PASS;
				case "thing1":
				case "thing2":
					Thing.onUse(p, st);
					return InteractionResult.SUCCESS;
				case "dilation":
					Dilation.onUse(p);
					return InteractionResult.SUCCESS;
				case "finder":
					Finder.onUse(p, hand);
					return InteractionResult.SUCCESS;
				case "egg":
					Egg.open(p);
					return InteractionResult.SUCCESS;
				case "restrictor":
					return Restrictor.onUse(p, st) ? InteractionResult.SUCCESS : InteractionResult.PASS;
				case "eye":
					Lives.onEyeUse(p, hand);
					return InteractionResult.SUCCESS;
				case "ticket":
					if (p.isShiftKeyDown()) Infinite.roster(p);
					else Infinite.useTicket(p, st);
					return InteractionResult.SUCCESS;
				case "portalwand":
					PortalWand.onUse(p);
					return InteractionResult.SUCCESS;
				case "snorlax":
					Snorlax.thrown(p);
					return InteractionResult.PASS;
				default:
					return InteractionResult.PASS;
			}
		});

		// ------------------------------------------------------------ right-click a block
		UseBlockCallback.EVENT.register((player, level, hand, hit) -> {
			if (level.isClientSide() || !(player instanceof ServerPlayer p)) return InteractionResult.PASS;
			ItemStack st = p.getItemInHand(hand);
			if (Restrictor.deny(p, st)) return InteractionResult.FAIL;
			if (Port.locked(p)) {
				Fx.bar(p, Cfg.s("port.messages.place-blocked", "You cannot place anything in the void."), ChatFormatting.DARK_PURPLE);
				return InteractionResult.FAIL;
			}
			if (hand == InteractionHand.MAIN_HAND) {
				if (Pedestals.click(p, hit.getBlockPos())) return InteractionResult.SUCCESS;
				if (RPedestal.click(p, hit.getBlockPos())) return InteractionResult.SUCCESS;
			}
			switch (Ids.of(st)) {
				case "egg":
					if (p.isShiftKeyDown()) Egg.open(p);
					return InteractionResult.FAIL;
				case "ticket":
					if (hand == InteractionHand.MAIN_HAND) Infinite.useTicket(p, st);
					return InteractionResult.FAIL;
				case "restrictor":
					if (hand == InteractionHand.MAIN_HAND) Restrictor.onUse(p, st);
					return InteractionResult.FAIL;
				case "eye":
					return InteractionResult.FAIL;
				case "port":
					Port.placed(p, st, hit);
					return InteractionResult.PASS;
				case "tpbutton":
				case "levbutton":
					Buttons.placed(p, st, hit);
					return InteractionResult.PASS;
				default:
					return InteractionResult.PASS;
			}
		});

		// ------------------------------------------------------------ right-click an entity
		UseEntityCallback.EVENT.register((player, level, hand, entity, hit) -> {
			if (level.isClientSide() || !(player instanceof ServerPlayer p) || hand != InteractionHand.MAIN_HAND) return InteractionResult.PASS;
			switch (Ids.of(p.getMainHandItem())) {
				case "division":
					Division.mark(p, entity);
					return InteractionResult.SUCCESS;
				case "restrictor":
					if (entity instanceof ServerPlayer v && Restrictor.openLiftMenu(p, v)) return InteractionResult.SUCCESS;
					return InteractionResult.PASS;
				case "index":
					if (entity instanceof ServerPlayer v && Index.open(p, v)) return InteractionResult.SUCCESS;
					return InteractionResult.PASS;
				default:
					return InteractionResult.PASS;
			}
		});

		// ------------------------------------------------------------ left-click an entity
		AttackEntityCallback.EVENT.register((player, level, hand, entity, hit) -> {
			if (level.isClientSide() || !(player instanceof ServerPlayer p) || hand != InteractionHand.MAIN_HAND) return InteractionResult.PASS;
			ItemStack st = p.getMainHandItem();
			if (Restrictor.deny(p, st)) return InteractionResult.FAIL;
			switch (Ids.of(st)) {
				case "division":
					Division.mark(p, entity);
					return InteractionResult.PASS;
				case "restrictor":
					if (entity instanceof ServerPlayer v) {
						Restrictor.hit(p, v, st);
						return InteractionResult.SUCCESS;
					}
					return InteractionResult.PASS;
				case "port":
					if (entity instanceof ServerPlayer v) {
						Port.hit(p, v);
						return InteractionResult.SUCCESS;
					}
					return InteractionResult.PASS;
				case "index":
					if (entity instanceof ServerPlayer v) {
						Index.scramble(p, v);
						return InteractionResult.SUCCESS;
					}
					return InteractionResult.PASS;
				default:
					return InteractionResult.PASS;
			}
		});

		AttackBlockCallback.EVENT.register((player, level, hand, pos, direction) -> {
			if (!level.isClientSide() && player instanceof ServerPlayer p) Book.startBreak(p, pos);
			return InteractionResult.PASS;
		});

		PlayerBlockBreakEvents.BEFORE.register((level, player, pos, state, blockEntity) -> {
			if (level.isClientSide() || !(player instanceof ServerPlayer p)) return true;
			ServerLevel sl = (ServerLevel) level;
			if (Restrictor.deny(p, p.getMainHandItem())) return false;
			if (Port.locked(p)) {
				Fx.bar(p, Cfg.s("port.messages.break-blocked", "You cannot break anything in the void."), ChatFormatting.DARK_PURPLE);
				return false;
			}
			String d = Fx.dimId(sl);
			if (Pedestals.protects(d, pos) || RPedestal.protects(d, pos)) return Perm.admin(p);
			if (Port.onBreak(p, sl, pos)) return false;
			if (Buttons.onBreak(p, sl, pos)) return false;
			return true;
		});

		// ------------------------------------------------------------ damage & death
		ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity, source, amount) -> {
			if (!Dilation.allowDamage(entity, source)) return false;
			if (!Book.allowDamage(entity, source)) return false;
			if (!Egg.allowDamage(entity, source)) return false;
			Entity att = source.getEntity();
			if (att instanceof ServerPlayer ap && source.getDirectEntity() == ap && Restrictor.blocked(ap, ap.getMainHandItem())) return false;
			Snorlax.onDamage(entity, source, amount);
			Division.onDamage(entity, source);
			Silhouette.onDamage(entity, source, amount);
			return true;
		});
		ServerLivingEntityEvents.AFTER_DAMAGE.register((entity, source, baseDamageTaken, damageTaken, blocked) -> Egg.afterDamage(entity, source));
		ServerLivingEntityEvents.ALLOW_DEATH.register((entity, source, amount) -> Thing.allowDeath(entity, source));
		ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) -> {
			if (entity instanceof ServerPlayer p) Lives.onDeath(p, source);
		});

		ServerChunkEvents.CHUNK_LOAD.register((world, chunk, newlyGenerated) -> {
			if (newlyGenerated) Pedestals.onNewChunk(world, chunk.getPos().getMinBlockX() >> 4, chunk.getPos().getMinBlockZ() >> 4);
		});

		LOG.info("Wisp SMP (Fabric) loaded.");
	}
}
