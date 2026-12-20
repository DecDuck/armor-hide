package dev.decduck.armorhide.test;

import io.netty.channel.embedded.EmbeddedChannel;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.BundlePacket;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientboundContainerSetSlotPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerCommonPacketListenerImpl;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

/** Reads packets that reached a mock player's embedded Netty channel. */
final class PacketCapture {
	private PacketCapture() {
	}

	static List<Packet<?>> drain(ServerPlayer player) {
		EmbeddedChannel channel = channel(player);
		channel.flush();
		List<Packet<?>> packets = new ArrayList<>();
		Object message;
		while ((message = channel.readOutbound()) != null) {
			if (message instanceof Packet<?> packet) {
				flatten(packet, packets);
			}
		}
		return packets;
	}

	static @Nullable ItemStack lastSlotUpdate(ServerPlayer player, int containerId, int slot) {
		ItemStack last = null;
		for (Packet<?> packet : drain(player)) {
			if (packet instanceof ClientboundContainerSetSlotPacket set && set.getContainerId() == containerId && set.getSlot() == slot) {
				last = set.getItem();
			}
		}
		return last;
	}

	private static void flatten(Packet<?> packet, List<Packet<?>> out) {
		if (packet instanceof BundlePacket<?> bundle) {
			bundle.subPackets().forEach(sub -> flatten(sub, out));
		} else {
			out.add(packet);
		}
	}

	private static EmbeddedChannel channel(ServerPlayer player) {
		try {
			Field connectionField = ServerCommonPacketListenerImpl.class.getDeclaredField("connection");
			connectionField.setAccessible(true);
			Connection connection = (Connection) connectionField.get(player.connection);
			Field channelField = Connection.class.getDeclaredField("channel");
			channelField.setAccessible(true);
			return (EmbeddedChannel) channelField.get(connection);
		} catch (ReflectiveOperationException e) {
			throw new IllegalStateException("Cannot access mock player channel", e);
		}
	}
}
