package dev.homes;

import dev.homes.command.HomeCommands;
import dev.homes.data.HomeStore;
import net.fabricmc.api.ModInitializer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class HomesMod implements ModInitializer {
	public static final String MOD_ID = "homes";
	public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

	@Override
	public void onInitialize() {
		HomeStore.registerLifecycleEvents();
		HomeCommands.register();
	}
}
