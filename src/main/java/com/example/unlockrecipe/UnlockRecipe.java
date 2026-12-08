package com.example.unlockrecipe;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeManager;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Server side mod: whenever a player joins the world, run {@code /recipe give <player> *} for them.
 *
 * <p>Nothing is recorded about previous visits: the command is executed on every join, exactly as
 * asked. Re-running it is harmless - vanilla simply reports that no new recipes were given when the
 * player already knows all of them.
 *
 * <p>No {@code dist} is set on purpose. A mod without a {@code dist} restriction is loaded on both
 * the dedicated server and the physical client, so the integrated server of singleplayer / LAN runs
 * through the same code path. The mod itself has no client behaviour.
 */
@Mod(UnlockRecipe.MOD_ID)
public final class UnlockRecipe {
	public static final String MOD_ID = "unlockrecipe";
	public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

	/** {@code *} is the vanilla wildcard of {@code /recipe give}: every recipe the server knows. */
	private static final String ALL_RECIPES = "*";

	/**
	 * Players seen joining, whose recipe command has not run yet. A plain set is enough: it is only
	 * ever touched from the server thread.
	 */
	private static final Set<UUID> PENDING = new LinkedHashSet<>();

	public UnlockRecipe() {
		// NeoForge fires PlayerLoggedInEvent at the end of PlayerList#placeNewPlayer, after the
		// joining player has been added to the player list - unlike Fabric's
		// ServerPlayConnectionEvents.JOIN, which fires at the head of placeNewPlayer. A name selector
		// such as "Steve" would therefore resolve here. The command is still deferred to the end of
		// the tick: login is not fully finished while placeNewPlayer runs, and recording the UUID
		// here keeps the Fabric 1.0.1 behaviour (remember on join, execute once the tick is over).
		NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedInEvent event) -> {
			if (event.getEntity() instanceof ServerPlayer player) {
				PENDING.add(player.getUUID());
			}
		});

		// ServerTickEvent.Post is the NeoForge replacement for Fabric's
		// ServerTickEvents.END_SERVER_TICK: it fires after the server has ticked the world/players,
		// so the join started in placeNewPlayer is complete.
		NeoForge.EVENT_BUS.addListener((ServerTickEvent.Post event) -> runPending(event.getServer()));

		LOGGER.info("unlockrecipe ready: every joining player gets /recipe give <player> {}", ALL_RECIPES);
	}

	private static void runPending(MinecraftServer server) {
		if (PENDING.isEmpty()) {
			return;
		}

		List<UUID> joining = new ArrayList<>(PENDING);
		PENDING.clear();

		for (UUID uuid : joining) {
			ServerPlayer player = server.getPlayerList().getPlayer(uuid);

			// null when the player already left again, e.g. a connection that dropped during login.
			if (player != null) {
				giveAllRecipes(server, player);
			}
		}
	}

	private static void giveAllRecipes(MinecraftServer server, ServerPlayer player) {
		String name = player.getScoreboardName();
		RecipeManager recipes = server.getRecipeManager();

		int knownBefore = countKnown(player, recipes);
		String command = "recipe give " + name + " " + ALL_RECIPES;

		try {
			// MinecraftServer#createCommandSourceStack is the console source: permission level 4 and
			// a name of "Server", so it works with cheats disabled and for players that are not OP.
			// The command reports its own result (success or "no new recipes") to the server log.
			server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), command);
		} catch (Throwable t) {
			LOGGER.error("{} joined, but /{} could not be executed", name, command, t);
			return;
		}

		int knownAfter = countKnown(player, recipes);
		LOGGER.info("{} joined -> /{} : {} -> {} of {} recipes unlocked for the player",
				name, command, knownBefore, knownAfter, recipes.getRecipes().size());
	}

	/**
	 * The recipe book is a set of resource keys, so the known recipes have to be counted rather
	 * than read from a size. Used only to log the effect of the command.
	 */
	private static int countKnown(ServerPlayer player, RecipeManager recipes) {
		int known = 0;

		for (RecipeHolder<?> recipe : recipes.getRecipes()) {
			if (player.getRecipeBook().contains(recipe.id())) {
				known++;
			}
		}

		return known;
	}
}
