package com.ironhorse;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import com.mojang.brigadier.Command;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.entity.event.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.Vec3;

/** Session-level orchestration: builds the loop on a fresh world, spawns the train, routes interactions. */
final class TrainManager {
	private static Train train;
	private static boolean started;
	private static int[] site; // cx, y, cz
	private static int cooldown = 40;
	private static final List<Entity> pendingDiscard = new ArrayList<>();
	private static UUID master;

	private TrainManager() {}

	static void init() {
		// Anything this mod spawned in an earlier session is stale (the train state lives in memory): remove it.
		ServerEntityEvents.ENTITY_LOAD.register((entity, level) -> {
			var tags = entity.getTags();
			if (tags.contains("ih") && !tags.contains(Util.SESSION)) pendingDiscard.add(entity);
		});

		ServerTickEvents.END_SERVER_TICK.register(TrainManager::tick);

		// /ironhorse locate -> tells you where the train and the station are
		CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) ->
				dispatcher.register(Commands.literal("ironhorse")
						.then(Commands.literal("locate").executes(ctx -> {
							String msg;
							ServerLevel ow = ctx.getSource().getServer().overworld();
							Entity loco = train == null ? null : Util.get(ow, train.loco);
							if (site == null) {
								msg = "Iron Horse: the loop is not built yet - try again in a moment.";
							} else if (loco != null) {
								msg = String.format("Iron Horse: train at %d %d %d | station at %d %d %d (Overworld)",
										(int) loco.getX(), (int) loco.getY(), (int) loco.getZ(),
										site[0], site[1], site[2] + WorldBuilder.R);
							} else {
								msg = String.format("Iron Horse: station at %d %d %d (Overworld) - the train is respawning.",
										site[0], site[1], site[2] + WorldBuilder.R);
							}
							final String out = msg;
							ctx.getSource().sendSuccess(() -> Component.literal(out), false);
							return Command.SINGLE_SUCCESS;
						}))));

		UseEntityCallback.EVENT.register((player, level, hand, entity, hit) -> {
			if (!(player instanceof ServerPlayer sp) || !(level instanceof ServerLevel)) return InteractionResult.PASS;
			if (train != null && train.interact(sp, entity, hand)) return InteractionResult.SUCCESS;
			return InteractionResult.PASS;
		});
	}

	private static void tick(MinecraftServer server) {
		if (!pendingDiscard.isEmpty()) {
			for (Entity e : pendingDiscard) e.discard();
			pendingDiscard.clear();
		}
		ServerLevel level = server.overworld();
		if (level == null) return;

		if (!started) {
			started = true;
			setup(server, level);
		}
		if (site == null) return;

		if (train != null) {
			train.tick(level);
			if (train.dead) {
				IronHorse.LOGGER.info("Train was destroyed - respawning at the station.");
				train.cleanup(level);
				train = null;
				cooldown = 200;
			}
		} else if (--cooldown <= 0) {
			train = Train.spawn(level, new BlockPos(site[0], site[1], site[2] + WorldBuilder.R));
		}
	}

	private static void setup(MinecraftServer server, ServerLevel level) {
		Path file = server.getWorldPath(LevelResource.ROOT).resolve("ironhorse_site.txt");
		try {
			if (Files.exists(file)) {
				String[] p = Files.readString(file).trim().split(",");
				site = new int[] { Integer.parseInt(p[0]), Integer.parseInt(p[1]), Integer.parseInt(p[2]) };
			} else {
				site = WorldBuilder.findSite(level);
				WorldBuilder.build(level, site[0], site[1], site[2]);
				Files.writeString(file, site[0] + "," + site[1] + "," + site[2]);
				IronHorse.LOGGER.info("Built the delivery loop at {} {} {}", site[0], site[1], site[2]);
			}
		} catch (IOException | RuntimeException ex) {
			IronHorse.LOGGER.error("Iron Horse could not set up the world", ex);
			site = null;
			return;
		}
		WorldBuilder.forceLoad(level, site[0], site[2]);

		// The station master (a villager) who receives deliveries.
		master = UUID.randomUUID();
		Util.summon(level, "minecraft:villager", site[0] + 4.5, site[1] + 0.5, site[2] + WorldBuilder.R + 2.5, master,
				"NoAI:1b,Invulnerable:1b,PersistenceRequired:1b,Rotation:[180f,0f],CustomName:\"Station Master\","
						+ "CustomNameVisible:1b,VillagerData:{profession:\"minecraft:cartographer\",level:2,type:\"minecraft:plains\"}");
	}
}
