package dev.crossserverchat;

import dev.crossserverchat.protocol.RelayMessage;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import net.kyori.adventure.text.minimessage.tag.standard.StandardTags;
import net.kyori.adventure.text.serializer.gson.GsonComponentSerializer;
import net.kyori.adventure.text.serializer.json.JSONOptions;

public final class MessageFormatter {
	private static final int MC_1_20_1_DATA_VERSION = 3465;

	private static final MiniMessage MINI_MESSAGE = MiniMessage.builder()
			.tags(TagResolver.builder()
					.resolver(StandardTags.color())
					.resolver(StandardTags.decorations())
					.resolver(StandardTags.reset())
					.resolver(StandardTags.gradient())
					.resolver(StandardTags.rainbow())
					.resolver(StandardTags.transition())
					.resolver(StandardTags.pride())
					.resolver(StandardTags.font())
					.resolver(StandardTags.newline())
					.build())
			.build();

	private static final GsonComponentSerializer GSON_SERIALIZER = GsonComponentSerializer.builder()
			.options(JSONOptions.byDataVersion().at(MC_1_20_1_DATA_VERSION))
			.build();

	private MessageFormatter() {
	}

	public static Component render(String format, RelayMessage message) {
		String template = format
				.replace("%server%", "<server/>")
				.replace("%player%", "<player/>")
				.replace("%message%", "<message/>");

		return MINI_MESSAGE.deserialize(
				template,
				Placeholder.unparsed("server", message.server()),
				Placeholder.unparsed("player", message.playerName()),
				Placeholder.unparsed("message", message.text())
		);
	}

	public static Component renderPlayerListDisplay(String displayFormat, String server, String playerName) {
		String template = displayFormat
				.replace("%server%", "<server/>")
				.replace("%player%", "<player/>");

		return MINI_MESSAGE.deserialize(
				template,
				Placeholder.unparsed("server", server),
				Placeholder.unparsed("player", playerName)
		);
	}

	public static net.minecraft.network.chat.Component renderNative(String format, RelayMessage message) {
		return toMinecraftComponent(render(format, message));
	}

	public static net.minecraft.network.chat.Component renderPlayerListDisplayNative(
			String displayFormat,
			String server,
			String playerName
	) {
		return toMinecraftComponent(renderPlayerListDisplay(displayFormat, server, playerName));
	}

	public static net.minecraft.network.chat.Component toMinecraftComponent(Component component) {
		String json = GSON_SERIALIZER.serialize(component);
		net.minecraft.network.chat.Component parsed = net.minecraft.network.chat.Component.Serializer.fromJson(json);
		return parsed != null ? parsed : net.minecraft.network.chat.Component.empty();
	}
}
