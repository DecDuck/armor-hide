package dev.decduck.armorhide.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.decduck.armorhide.ArmorVisuals;
import dev.decduck.armorhide.HiddenArmor;
import net.minecraft.network.protocol.game.ServerboundContainerClickPacket;
import net.minecraft.network.protocol.game.ServerboundSetCreativeModeSlotPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerGamePacketListenerImpl.class)
abstract class ServerGamePacketListenerImplMixin {
	@Shadow
	public ServerPlayer player;

	/**
	 * The client predicts armor clicks and only reports item hashes, so a real armor
	 * prediction would otherwise never be corrected to the hidden variant.
	 */
	@Inject(method = "handleContainerClick", at = @At("TAIL"))
	private void armorHide$resyncAfterClick(ServerboundContainerClickPacket packet, CallbackInfo ci) {
		if (!HiddenArmor.isHidden(this.player) || this.player.containerMenu != this.player.inventoryMenu) {
			return;
		}
		for (int i = InventoryMenu.ARMOR_SLOT_START; i < InventoryMenu.ARMOR_SLOT_END; i++) {
			if (packet.changedSlots().containsKey(i)) {
				HiddenArmor.resyncOwnArmor(this.player);
				return;
			}
		}
	}

	/**
	 * Creative clients send full stacks back, so undo the visual edit before it is stored.
	 */
	@ModifyExpressionValue(
		method = "handleSetCreativeModeSlot",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/network/protocol/game/ServerboundSetCreativeModeSlotPacket;itemStack()Lnet/minecraft/world/item/ItemStack;"
		)
	)
	private ItemStack armorHide$restoreCreativeItem(ItemStack original, ServerboundSetCreativeModeSlotPacket packet) {
		return ArmorVisuals.restore(original);
	}
}
