package dev.decduck.armorhide.test;

import com.mojang.datafixers.util.Pair;
import dev.decduck.armorhide.ArmorVisuals;
import dev.decduck.armorhide.HiddenArmor;
import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import java.util.List;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.HashedPatchMap;
import net.minecraft.network.HashedStack;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundBundlePacket;
import net.minecraft.network.protocol.game.ClientboundSetEquipmentPacket;
import net.minecraft.network.protocol.game.ServerboundContainerClickPacket;
import net.minecraft.network.protocol.game.ServerboundSetCreativeModeSlotPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.HashOps;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.equipment.Equippable;
import net.minecraft.world.level.GameType;

@SuppressWarnings("removal")
public class ArmorHideGameTests {
	private static final int CHEST_MENU_SLOT = 6;
	private static final int INVENTORY_MENU_SLOT = 9;

	@GameTest
	public void wearerReceivesHiddenArmorOnToggle(GameTestHelper helper) {
		ServerPlayer wearer = helper.makeMockServerPlayerInLevel();
		wearer.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.DIAMOND_CHESTPLATE));
		wearer.inventoryMenu.broadcastChanges();
		PacketCapture.drain(wearer);

		HiddenArmor.setHidden(wearer, true);
		ItemStack sent = PacketCapture.lastSlotUpdate(wearer, 0, CHEST_MENU_SLOT);
		helper.assertTrue(isModelHidden(sent), "Wearer should receive a model-less chestplate, got " + sent);
		helper.assertTrue(hasModel(wearer.getItemBySlot(EquipmentSlot.CHEST)), "Server-side chestplate must stay intact");

		HiddenArmor.setHidden(wearer, false);
		sent = PacketCapture.lastSlotUpdate(wearer, 0, CHEST_MENU_SLOT);
		helper.assertTrue(sent != null && ItemStack.matches(sent, wearer.getItemBySlot(EquipmentSlot.CHEST)), "Wearer should get the real chestplate back");

		remove(helper, wearer);
	}

	@GameTest
	public void observersReceiveHiddenEquipment(GameTestHelper helper) {
		ServerPlayer wearer = helper.makeMockServerPlayerInLevel();
		ServerPlayer observer = helper.makeMockServerPlayerInLevel();
		wearer.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.NETHERITE_HELMET));
		wearer.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.DIAMOND_CHESTPLATE));
		wearer.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.DIAMOND_SWORD));
		HiddenArmor.setHidden(wearer, true);
		PacketCapture.drain(observer);

		ClientboundSetEquipmentPacket equipment = equipmentOf(wearer);
		observer.connection.send(equipment);
		observer.connection.send(new ClientboundBundlePacket(List.of(equipment)));
		List<ClientboundSetEquipmentPacket> received = equipmentPackets(observer);
		helper.assertTrue(received.size() == 2, "Expected direct and bundled equipment packets, got " + received.size());
		for (ClientboundSetEquipmentPacket packet : received) {
			helper.assertTrue(isModelHidden(slot(packet, EquipmentSlot.HEAD)), "Helmet must keep an (unknown) asset so it isn't drawn as a head item");
			helper.assertTrue(isModelHidden(slot(packet, EquipmentSlot.CHEST)), "Observer should see a model-less chestplate");
			helper.assertTrue(slot(packet, EquipmentSlot.MAINHAND).is(Items.DIAMOND_SWORD), "Non-armor slots must be untouched");
		}

		HiddenArmor.setHidden(wearer, false);
		PacketCapture.drain(observer);
		observer.connection.send(equipmentOf(wearer));
		helper.assertTrue(hasModel(slot(equipmentPackets(observer).getFirst(), EquipmentSlot.CHEST)), "Visible armor must be sent unchanged");

		remove(helper, wearer);
		remove(helper, observer);
	}

	@GameTest
	public void predictedClickEquipIsCorrected(GameTestHelper helper) {
		ServerPlayer wearer = helper.makeMockServerPlayerInLevel();
		HiddenArmor.setHidden(wearer, true);
		ItemStack chestplate = new ItemStack(Items.DIAMOND_CHESTPLATE);
		wearer.getInventory().setItem(INVENTORY_MENU_SLOT, chestplate.copy());
		wearer.inventoryMenu.broadcastChanges();
		PacketCapture.drain(wearer);

		HashedPatchMap.HashGenerator hasher = hasher(wearer);
		Int2ObjectMap<HashedStack> predicted = new Int2ObjectOpenHashMap<>();
		predicted.put(INVENTORY_MENU_SLOT, HashedStack.EMPTY);
		predicted.put(CHEST_MENU_SLOT, HashedStack.create(chestplate, hasher));
		wearer.connection.handleContainerClick(new ServerboundContainerClickPacket(
			0, wearer.inventoryMenu.getStateId(), (short) INVENTORY_MENU_SLOT, (byte) 0, ContainerInput.QUICK_MOVE, predicted, HashedStack.EMPTY
		));

		helper.assertTrue(wearer.getItemBySlot(EquipmentSlot.CHEST).is(Items.DIAMOND_CHESTPLATE), "Shift-click should equip the chestplate");
		ItemStack sent = PacketCapture.lastSlotUpdate(wearer, 0, CHEST_MENU_SLOT);
		helper.assertTrue(isModelHidden(sent), "Client's real-model prediction should be replaced, got " + sent);

		remove(helper, wearer);
	}

	@GameTest
	public void creativeEchoIsRestored(GameTestHelper helper) {
		ServerPlayer wearer = helper.makeMockServerPlayerInLevel();
		wearer.setGameMode(GameType.CREATIVE);
		HiddenArmor.setHidden(wearer, true);
		ItemStack real = new ItemStack(Items.NETHERITE_CHESTPLATE);
		real.set(DataComponents.CUSTOM_NAME, Component.literal("Keep me"));

		wearer.connection.handleSetCreativeModeSlot(new ServerboundSetCreativeModeSlotPacket((short) CHEST_MENU_SLOT, ArmorVisuals.hide(real)));

		ItemStack stored = wearer.getItemBySlot(EquipmentSlot.CHEST);
		helper.assertTrue(ItemStack.matches(stored, real), "Creative echo should be restored exactly, got " + stored);
		remove(helper, wearer);
	}

	private static ClientboundSetEquipmentPacket equipmentOf(ServerPlayer player) {
		return new ClientboundSetEquipmentPacket(player.getId(), List.of(
			Pair.of(EquipmentSlot.HEAD, player.getItemBySlot(EquipmentSlot.HEAD).copy()),
			Pair.of(EquipmentSlot.CHEST, player.getItemBySlot(EquipmentSlot.CHEST).copy()),
			Pair.of(EquipmentSlot.MAINHAND, player.getItemBySlot(EquipmentSlot.MAINHAND).copy())
		));
	}

	private static List<ClientboundSetEquipmentPacket> equipmentPackets(ServerPlayer player) {
		return PacketCapture.drain(player).stream()
			.filter(ClientboundSetEquipmentPacket.class::isInstance)
			.map(ClientboundSetEquipmentPacket.class::cast)
			.toList();
	}

	private static ItemStack slot(ClientboundSetEquipmentPacket packet, EquipmentSlot slot) {
		return packet.getSlots().stream().filter(p -> p.getFirst() == slot).findFirst().orElseThrow().getSecond();
	}

	private static boolean isModelHidden(ItemStack stack) {
		Equippable equippable = stack == null ? null : stack.get(DataComponents.EQUIPPABLE);
		return equippable != null && equippable.assetId().filter(ArmorVisuals.HIDDEN_ASSET::equals).isPresent();
	}

	private static boolean hasModel(ItemStack stack) {
		Equippable equippable = stack.get(DataComponents.EQUIPPABLE);
		return equippable != null && equippable.assetId().filter(id -> !id.equals(ArmorVisuals.HIDDEN_ASSET)).isPresent();
	}

	private static HashedPatchMap.HashGenerator hasher(ServerPlayer player) {
		var ops = player.registryAccess().createSerializationContext(HashOps.CRC32C_INSTANCE);
		return component -> component.encodeValue(ops).getOrThrow().asInt();
	}

	private static void remove(GameTestHelper helper, ServerPlayer player) {
		helper.getLevel().getServer().getPlayerList().remove(player);
		helper.succeed();
	}
}
