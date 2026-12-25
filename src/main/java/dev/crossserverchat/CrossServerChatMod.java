package dev.crossserverchat;

import dev.crossserverchat.command.CrossServerChatCommand;
import dev.crossserverchat.config.RelayConfig;
import dev.crossserverchat.config.RelayConfigManager;
import dev.crossserverchat.net.RedisRelayManager;
import dev.crossserverchat.protocol.MessageType;
import dev.crossserverchat.protocol.RelayMessage;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.event.ServerChatEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStartedEvent;
import net.minecraftforge.event.server.ServerStoppingEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.IExtensionPoint;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.loading.FMLEnvironment;
import net.minecraftforge.fml.loading.FMLPaths;
import net.minecraftforge.network.NetworkConstants;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;

import static dev.crossserverchat.CrossServerChatConstants.MOD_ID;

@Mod(MOD_ID)
public final class CrossServerChatMod {
	private static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

	private RelayConfig initialConfig;
	private RelayConfigManager configManager;
	private volatile RedisRelayManager relayManager;

	@SuppressWarnings("removal")
	public CrossServerChatMod() {
		ModLoadingContext.get().registerExtensionPoint(
				IExtensionPoint.DisplayTest.class,
				() -> new IExtensionPoint.DisplayTest(
						() -> NetworkConstants.IGNORESERVERONLY,
						(remoteVersion, isFromServer) -> true
				)
		);

		if (FMLEnvironment.dist != Dist.DEDICATED_SERVER) {
			return;
		}

		configManager = new RelayConfigManager(FMLPaths.CONFIGDIR.get(), LOGGER);
		try {
			initialConfig = configManager.load();
		} catch (IOException exception) {
			LOGGER.error("CrossServerChat is stopped because its configuration could not be loaded; fix it and run /crossserverchat reload", exception);
		}

		IEventBus forgeBus = MinecraftForge.EVENT_BUS;
		forgeBus.addListener(this::onServerStarted);
		forgeBus.addListener(this::onServerStopping);
		forgeBus.addListener(this::onRegisterCommands);
		forgeBus.addListener(EventPriority.LOWEST, false, ServerChatEvent.class, this::onServerChat);
		forgeBus.addListener(this::onPlayerLoggedIn);
		forgeBus.addListener(this::onPlayerLoggedOut);
		forgeBus.addListener(EventPriority.LOWEST, false, LivingDeathEvent.class, this::onLivingDeath);
	}

	private void onServerStarted(ServerStartedEvent event) {
		MinecraftServer server = event.getServer();
		RedisRelayManager manager = new RedisRelayManager(
				server,
				configManager,
				LOGGER,
				(relay, message) -> showRemoteMessage(server, relay, message)
		);
		relayManager = manager;
		if (initialConfig != null) {
			manager.start(initialConfig);
		}
	}

	private void onServerStopping(ServerStoppingEvent event) {
		stopRelay();
	}

	private void onRegisterCommands(RegisterCommandsEvent event) {
		CrossServerChatCommand.register(event.getDispatcher(), this::reload);
	}

	private void onServerChat(ServerChatEvent event) {
		publishMessage(MessageType.PLAYER_CHAT, event.getPlayer(), event.getMessage().getString());
	}

	private void onPlayerLoggedIn(PlayerEvent.PlayerLoggedInEvent event) {
		if (event.getEntity() instanceof ServerPlayer player) {
			publishMessage(MessageType.PLAYER_JOIN, player, "");
			RedisRelayManager manager = relayManager;
			if (manager != null) {
				manager.playerJoined(player);
			}
		}
	}

	private void onPlayerLoggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
		if (event.getEntity() instanceof ServerPlayer player) {
			publishMessage(MessageType.PLAYER_LEAVE, player, "");
			RedisRelayManager manager = relayManager;
			if (manager != null) {
				manager.playerDisconnected(player);
			}
		}
	}

	private void onLivingDeath(LivingDeathEvent event) {
		if (event.getEntity() instanceof ServerPlayer player) {
			publishMessage(
					MessageType.PLAYER_DEATH,
					player,
					player.getCombatTracker().getDeathMessage().getString()
			);
		}
	}

	private boolean reload(CommandSourceStack source) {
		RedisRelayManager manager = relayManager;
		if (manager == null) {
			return false;
		}
		return manager.requestReload(result -> source.getServer().execute(() -> {
			if (result.success()) {
				source.sendSuccess(() -> Component.literal(result.message()), false);
			} else {
				source.sendFailure(Component.literal(result.message()));
			}
		}));
	}

	private void publishMessage(MessageType type, ServerPlayer sender, String text) {
		RedisRelayManager current = relayManager;
		if (current == null) {
			return;
		}

		String oneLine = text.replace('\n', ' ').replace('\r', ' ');
		if ((type == MessageType.PLAYER_CHAT || type == MessageType.PLAYER_DEATH) && oneLine.isBlank()) {
			return;
		}
		if (oneLine.length() > RelayMessage.MAX_TEXT_LENGTH) {
			oneLine = oneLine.substring(0, RelayMessage.MAX_TEXT_LENGTH);
		}
		current.publish(type, sender.getUUID(), sender.getName().getString(), oneLine);
	}

	private void showRemoteMessage(
			MinecraftServer server,
			RelayConfig.MessageRelay relay,
			RelayMessage message
	) {
		// Socket callbacks run off-thread. Minecraft state must only be touched
		// after handing the work back to the server thread.
		server.execute(() -> {
			Component rendered = MessageFormatter.renderNative(relay.messageFormat(), message);
			for (ServerPlayer player : server.getPlayerList().getPlayers()) {
				player.sendSystemMessage(rendered);
			}
		});
	}

	private void stopRelay() {
		RedisRelayManager current = relayManager;
		relayManager = null;
		if (current != null) {
			current.stop();
		}
	}
}
