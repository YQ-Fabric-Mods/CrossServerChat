package dev.crossserverchat.command;

import com.mojang.brigadier.Command;
import com.mojang.brigadier.CommandDispatcher;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;

public final class CrossServerChatCommand {
	private static final int GAMEMASTER_PERMISSION_LEVEL = 2;

	private CrossServerChatCommand() {
	}

	public static void register(
			CommandDispatcher<CommandSourceStack> dispatcher,
			ReloadHandler reloadHandler
	) {
		dispatcher.register(Commands.literal("crossserverchat")
				.requires(source -> source.hasPermission(GAMEMASTER_PERMISSION_LEVEL))
				.then(Commands.literal("reload")
						.executes(context -> reload(context.getSource(), reloadHandler))));
	}

	private static int reload(CommandSourceStack source, ReloadHandler reloadHandler) {
		if (!reloadHandler.reload(source)) {
			source.sendFailure(Component.literal("A CrossServerChat reload is already running."));
			return 0;
		}

		source.sendSuccess(() -> Component.literal("CrossServerChat reload started."), false);
		return Command.SINGLE_SUCCESS;
	}

	@FunctionalInterface
	public interface ReloadHandler {
		boolean reload(CommandSourceStack source);
	}
}
