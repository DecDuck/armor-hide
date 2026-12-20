package dev.decduck.armorhide;

import com.mojang.datafixers.util.Pair;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBundlePacket;
import net.minecraft.network.protocol.game.ClientboundContainerSetContentPacket;
import net.minecraft.network.protocol.game.ClientboundContainerSetSlotPacket;
import net.minecraft.network.protocol.game.ClientboundSetEquipmentPacket;
import net.minecraft.network.protocol.game.ClientboundSetPlayerInventoryPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

/**
 * Rewrites outgoing packets for one receiving player so hidden armor is sent without a model.
 * Returns the original packet instance when nothing needs to change.
 */
public final class PacketRewriter {
	private PacketRewriter() {
	}

	public static Packet<?> rewrite(ServerPlayer receiver, Packet<?> packet) {
		return switch (packet) {
			case ClientboundBundlePacket bundle -> rewriteBundle(receiver, bundle);
			case ClientboundSetEquipmentPacket equipment -> rewriteEquipment(receiver, equipment);
			case ClientboundContainerSetSlotPacket slot -> rewriteSlot(receiver, slot);
			case ClientboundContainerSetContentPacket content -> rewriteContent(receiver, content);
			case ClientboundSetPlayerInventoryPacket inventory -> rewriteInventory(receiver, inventory);
			default -> packet;
		};
	}

	@SuppressWarnings("unchecked")
	private static Packet<?> rewriteBundle(ServerPlayer receiver, ClientboundBundlePacket bundle) {
		List<Packet<? super ClientGamePacketListener>> packets = new ArrayList<>();
		boolean changed = false;
		for (Packet<? super ClientGamePacketListener> sub : bundle.subPackets()) {
			Packet<? super ClientGamePacketListener> rewritten = (Packet<? super ClientGamePacketListener>) rewrite(receiver, sub);
			changed |= rewritten != sub;
			packets.add(rewritten);
		}
		return changed ? new ClientboundBundlePacket(packets) : bundle;
	}

	private static Packet<?> rewriteEquipment(ServerPlayer receiver, ClientboundSetEquipmentPacket packet) {
		Entity entity = receiver.level().getEntity(packet.getEntity());
		if (!(entity instanceof ServerPlayer wearer) || !HiddenArmor.isHidden(wearer)) {
			return packet;
		}

		List<Pair<EquipmentSlot, ItemStack>> slots = new ArrayList<>(packet.getSlots().size());
		boolean changed = false;
		for (Pair<EquipmentSlot, ItemStack> pair : packet.getSlots()) {
			ItemStack item = pair.getSecond();
			if (HiddenArmor.isArmorSlot(pair.getFirst())) {
				ItemStack hidden = ArmorVisuals.hide(item);
				changed |= hidden != item;
				item = hidden;
			}
			slots.add(Pair.of(pair.getFirst(), item));
		}
		return changed ? new ClientboundSetEquipmentPacket(packet.getEntity(), slots) : packet;
	}

	private static Packet<?> rewriteSlot(ServerPlayer receiver, ClientboundContainerSetSlotPacket packet) {
		if (!isOwnInventory(receiver, packet.getContainerId()) || !HiddenArmor.isArmorMenuSlot(packet.getSlot())) {
			return packet;
		}
		ItemStack hidden = ArmorVisuals.hide(packet.getItem());
		return hidden == packet.getItem()
			? packet
			: new ClientboundContainerSetSlotPacket(packet.getContainerId(), packet.getStateId(), packet.getSlot(), hidden);
	}

	private static Packet<?> rewriteContent(ServerPlayer receiver, ClientboundContainerSetContentPacket packet) {
		if (!isOwnInventory(receiver, packet.containerId())) {
			return packet;
		}

		List<ItemStack> items = new ArrayList<>(packet.items());
		boolean changed = false;
		for (int i = 0; i < items.size(); i++) {
			if (HiddenArmor.isArmorMenuSlot(i)) {
				ItemStack hidden = ArmorVisuals.hide(items.get(i));
				changed |= hidden != items.get(i);
				items.set(i, hidden);
			}
		}
		return changed
			? new ClientboundContainerSetContentPacket(packet.containerId(), packet.stateId(), items, packet.carriedItem())
			: packet;
	}

	private static Packet<?> rewriteInventory(ServerPlayer receiver, ClientboundSetPlayerInventoryPacket packet) {
		EquipmentSlot slot = Inventory.EQUIPMENT_SLOT_MAPPING.get(packet.slot());
		if (slot == null || !HiddenArmor.isArmorSlot(slot) || !HiddenArmor.isHidden(receiver)) {
			return packet;
		}
		ItemStack hidden = ArmorVisuals.hide(packet.contents());
		return hidden == packet.contents() ? packet : new ClientboundSetPlayerInventoryPacket(packet.slot(), hidden);
	}

	private static boolean isOwnInventory(ServerPlayer receiver, int containerId) {
		return containerId == receiver.inventoryMenu.containerId && HiddenArmor.isHidden(receiver);
	}
}
