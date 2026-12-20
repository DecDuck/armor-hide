package dev.decduck.armorhide.mixin;

import dev.decduck.armorhide.PacketRewriter;
import net.minecraft.network.protocol.Packet;
import net.minecraft.server.network.ServerCommonPacketListenerImpl;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(ServerCommonPacketListenerImpl.class)
abstract class ServerCommonPacketListenerImplMixin {
	@ModifyVariable(
		method = "send(Lnet/minecraft/network/protocol/Packet;Lio/netty/channel/ChannelFutureListener;)V",
		at = @At("HEAD"),
		argsOnly = true
	)
	private Packet<?> armorHide$rewriteOutgoing(Packet<?> packet) {
		if ((Object) this instanceof ServerGamePacketListenerImpl game) {
			return PacketRewriter.rewrite(game.player, packet);
		}
		return packet;
	}
}
