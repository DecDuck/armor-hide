package dev.decduck.armorhide;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

/**
 * {@code /armor hide|show|toggle} for the executing player.
 */
public final class ArmorCommand {
	private ArmorCommand() {
	}

	public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
		dispatcher.register(Commands.literal("armor")
			.then(Commands.literal("hide").executes(ctx -> set(ctx, true)))
			.then(Commands.literal("show").executes(ctx -> set(ctx, false)))
			.then(Commands.literal("toggle").executes(ctx -> set(ctx, !HiddenArmor.isHidden(ctx.getSource().getPlayerOrException())))));
	}

	private static int set(CommandContext<CommandSourceStack> ctx, boolean hidden) throws CommandSyntaxException {
		ServerPlayer player = ctx.getSource().getPlayerOrException();
		HiddenArmor.setHidden(player, hidden);
		ctx.getSource().sendSuccess(() -> Component.literal(hidden ? "Your armor is now hidden." : "Your armor is now visible."), false);
		return 1;
	}
}
