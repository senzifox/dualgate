package dev.senzifox.dualgate;

import com.mojang.authlib.GameProfile;
import dev.senzifox.dualgate.command.DualgateCommand;
import dev.senzifox.dualgate.command.PasswordCommand;
import dev.senzifox.dualgate.config.ConfigFile;
import dev.senzifox.dualgate.config.InvalidConfigException;
import dev.senzifox.dualgate.configuration.PasswordConfigurationTask;
import dev.senzifox.dualgate.login.UnlicensedLogin;
import dev.senzifox.dualgate.login.UnlicensedProfiles;
import java.io.IOException;
import java.util.Optional;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.networking.v1.ServerConfigurationConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerConfigurationPacketListenerImpl;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class Dualgate implements ModInitializer {
	public static final String MOD_ID = "dualgate";
	public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

	private static volatile DualgateRuntime runtime;

	public static Optional<DualgateRuntime> runtime() {
		return Optional.ofNullable(runtime);
	}

	@Override
	public void onInitialize() {
		ConfigFile configFile = new ConfigFile(FabricLoader.getInstance().getConfigDir().resolve(MOD_ID + ".json"));
		ServerLifecycleEvents.SERVER_STARTING.register(server -> runtime = startRuntime(server, configFile));
		ServerLifecycleEvents.SERVER_STARTED.register(Dualgate::warnAboutServerProperties);
		ServerLifecycleEvents.SERVER_STOPPED.register(server -> stopRuntime());
		ServerConfigurationConnectionEvents.CONFIGURE.register((listener, server) ->
			runtime().ifPresent(active -> PasswordConfigurationTask.enqueueFor(listener, active)));
		ServerConfigurationConnectionEvents.DISCONNECT.register((listener, server) ->
			runtime().ifPresent(active -> releasePendingLogin(listener, active)));
		ServerPlayConnectionEvents.JOIN.register((listener, sender, server) ->
			runtime().ifPresent(active -> releaseJoinedPlayer(listener.player.getGameProfile(), active)));
		CommandRegistrationCallback.EVENT.register((dispatcher, context, selection) -> {
			DualgateCommand.register(dispatcher);
			PasswordCommand.register(dispatcher);
		});
	}

	private static DualgateRuntime startRuntime(MinecraftServer server, ConfigFile configFile) {
		try {
			return DualgateRuntime.start(server, configFile);
		} catch (InvalidConfigException | IOException exception) {
			throw new IllegalStateException("Dualgate could not start: " + exception.getMessage(), exception);
		}
	}

	private static void stopRuntime() {
		DualgateRuntime stopping = runtime;
		runtime = null;
		if (stopping == null) {
			return;
		}
		try {
			stopping.close();
		} catch (InterruptedException exception) {
			Thread.currentThread().interrupt();
		}
	}

	private static void releasePendingLogin(ServerConfigurationPacketListenerImpl listener, DualgateRuntime active) {
		String name = listener.getOwner().name();
		active.pendingLogins().find(name)
			.flatMap(UnlicensedLogin::task)
			.filter(task -> task.isFor(listener))
			.ifPresent(PasswordConfigurationTask::release);
		active.pendingLogins().releaseIfDisconnected(name);
	}

	private static void releaseJoinedPlayer(GameProfile profile, DualgateRuntime active) {
		if (UnlicensedProfiles.isUnlicensed(profile)) {
			active.pendingLogins().releaseJoinedPlayer(profile.name());
		}
	}

	private static void warnAboutServerProperties(MinecraftServer server) {
		if (!server.isDedicatedServer()) {
			return;
		}
		if (!server.usesAuthentication()) {
			LOGGER.warn("online-mode is false: Dualgate stays inactive and every player joins without a password");
		} else if (server.enforceSecureProfile()) {
			LOGGER.warn("enforce-secure-profile is true: unlicensed players cannot chat, set it to false in server.properties");
		}
	}
}
