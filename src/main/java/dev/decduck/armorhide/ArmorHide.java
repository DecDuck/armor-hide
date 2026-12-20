package dev.decduck.armorhide;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;

public final class ArmorHide implements ModInitializer {
	public static final String MOD_ID = "armor_hide";

	@Override
	public void onInitialize() {
		HiddenArmor.init();
		CommandRegistrationCallback.EVENT.register((dispatcher, context, selection) -> ArmorCommand.register(dispatcher));
	}
}
