package dev.decduck.armorhide;

import com.mojang.datafixers.util.Pair;
import com.mojang.serialization.Codec;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.network.protocol.game.ClientboundSetEquipmentPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.item.ItemStack;

/**
 * Per-player hidden flag (persisted on the player) plus helpers that force clients to
 * re-receive armor so the packet rewriter can apply the current state.
 */
public final class HiddenArmor {
	public static final AttachmentType<Boolean> HIDDEN = AttachmentRegistry.create(
		Identifier.fromNamespaceAndPath(ArmorHide.MOD_ID, "hidden"),
		builder -> builder.persistent(Codec.BOOL).copyOnDeath()
	);

	private HiddenArmor() {
	}

	static void init() {
		// Forces class loading so the attachment is registered during mod init.
	}

	public static boolean isHidden(ServerPlayer player) {
		return Boolean.TRUE.equals(player.getAttached(HIDDEN));
	}

	public static void setHidden(ServerPlayer player, boolean hidden) {
		if (hidden == isHidden(player)) {
			return;
		}
		if (hidden) {
			player.setAttached(HIDDEN, true);
		} else {
			player.removeAttached(HIDDEN);
		}
		resyncOwnArmor(player);
		resyncArmorForTrackers(player);
	}

	public static boolean isArmorSlot(EquipmentSlot slot) {
		return slot.getType() == EquipmentSlot.Type.HUMANOID_ARMOR;
	}

	public static boolean isArmorMenuSlot(int slot) {
		return slot >= InventoryMenu.ARMOR_SLOT_START && slot < InventoryMenu.ARMOR_SLOT_END;
	}

	/**
	 * Marks the wearer's armor slots as out of date so the next broadcast resends them.
	 * Needed because the server only compares item hashes reported by the client.
	 */
	public static void resyncOwnArmor(ServerPlayer player) {
		InventoryMenu menu = player.inventoryMenu;
		boolean dirty = false;
		for (int i = InventoryMenu.ARMOR_SLOT_START; i < InventoryMenu.ARMOR_SLOT_END; i++) {
			if (!menu.getSlot(i).getItem().isEmpty()) {
				menu.setRemoteSlot(i, ItemStack.EMPTY);
				dirty = true;
			}
		}
		if (dirty) {
			menu.broadcastChanges();
		}
	}

	private static void resyncArmorForTrackers(ServerPlayer player) {
		List<Pair<EquipmentSlot, ItemStack>> slots = new ArrayList<>();
		for (EquipmentSlot slot : EquipmentSlot.VALUES) {
			if (isArmorSlot(slot)) {
				slots.add(Pair.of(slot, player.getItemBySlot(slot).copy()));
			}
		}
		player.level().getChunkSource().sendToTrackingPlayers(player, new ClientboundSetEquipmentPacket(player.getId(), slots));
	}
}
