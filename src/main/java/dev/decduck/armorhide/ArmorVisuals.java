package dev.decduck.armorhide;

import java.util.Optional;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.equipment.EquipmentAsset;
import net.minecraft.world.item.equipment.EquipmentAssets;
import net.minecraft.world.item.equipment.Equippable;

/**
 * Produces client-facing copies of armor whose equipment asset doesn't exist, and reverses
 * that when a creative client echoes such a copy back to the server.
 *
 * <p>The asset is swapped for an unknown one rather than removed: with no asset, the client
 * draws head-slot items as a floating item model instead of skipping them.
 */
public final class ArmorVisuals {
	public static final ResourceKey<EquipmentAsset> HIDDEN_ASSET =
		ResourceKey.create(EquipmentAssets.ROOT_ID, Identifier.fromNamespaceAndPath(ArmorHide.MOD_ID, "hidden"));
	private static final String MARKER = "armor_hide:asset_id";

	private ArmorVisuals() {
	}

	public static ItemStack hide(ItemStack stack) {
		Equippable equippable = stack.get(DataComponents.EQUIPPABLE);
		if (equippable == null || equippable.assetId().isEmpty() || equippable.assetId().get().equals(HIDDEN_ASSET)) {
			return stack;
		}

		String assetId = equippable.assetId().get().identifier().toString();
		ItemStack copy = stack.copy();
		copy.set(DataComponents.EQUIPPABLE, withAsset(equippable, Optional.of(HIDDEN_ASSET)));
		CustomData.update(DataComponents.CUSTOM_DATA, copy, tag -> tag.putString(MARKER, assetId));
		return copy;
	}

	public static ItemStack restore(ItemStack stack) {
		CustomData data = stack.get(DataComponents.CUSTOM_DATA);
		Equippable equippable = stack.get(DataComponents.EQUIPPABLE);
		if (data == null || equippable == null) {
			return stack;
		}

		Optional<String> assetId = data.copyTag().getString(MARKER);
		if (assetId.isEmpty()) {
			return stack;
		}

		Identifier id = Identifier.tryParse(assetId.get());
		ItemStack copy = stack.copy();
		if (id != null) {
			ResourceKey<EquipmentAsset> key = ResourceKey.create(EquipmentAssets.ROOT_ID, id);
			copy.set(DataComponents.EQUIPPABLE, withAsset(equippable, Optional.of(key)));
		}
		CustomData.update(DataComponents.CUSTOM_DATA, copy, tag -> tag.remove(MARKER));
		return copy;
	}

	private static Equippable withAsset(Equippable e, Optional<ResourceKey<EquipmentAsset>> assetId) {
		return new Equippable(
			e.slot(),
			e.equipSound(),
			assetId,
			e.cameraOverlay(),
			e.allowedEntities(),
			e.dispensable(),
			e.swappable(),
			e.damageOnHurt(),
			e.equipOnInteract(),
			e.canBeSheared(),
			e.shearingSound()
		);
	}
}
