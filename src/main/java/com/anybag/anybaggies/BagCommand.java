package com.anybag.anybaggies;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.item.ItemArgument;
import net.minecraft.commands.arguments.item.ItemInput;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;

public class BagCommand {

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(
            Commands.literal("bag")
                .then(
                    Commands.argument("item", ItemArgument.item())  // ← changed
                        .executes(ctx -> giveBag(
                            ctx,
                            BuiltInRegistries.ITEM.getKey(
                                ItemArgument.getItem(ctx, "item").getItem()  // ← changed
                            ),
                            1
                        ))
                        .then(
                            Commands.argument("count", IntegerArgumentType.integer(1, 64))
                                .executes(ctx -> giveBag(
                                    ctx,
                                    BuiltInRegistries.ITEM.getKey(
                                        ItemArgument.getItem(ctx, "item").getItem()  // ← changed
                                    ),
                                    IntegerArgumentType.getInteger(ctx, "count")
                                ))
                        )
                )
        );
    }

    private static int giveBag(
            CommandContext<CommandSourceStack> ctx,
            ResourceLocation itemId,   // ← now a ResourceLocation directly
            int count) throws CommandSyntaxException {

        CommandSourceStack source = ctx.getSource();
        ServerPlayer player = source.getPlayerOrException();

        // No need to validate the item exists — ItemArgument already does that!

        // Check addictives mod baggie exists
        ResourceLocation baggieId = ResourceLocation.parse("addictives:baggie");

        if (!BuiltInRegistries.ITEM.containsKey(baggieId)) {
            source.sendFailure(Component.literal(
                "Addictives mod is not loaded!"
            ));
            return 0;
        }

        String itemName = itemId.toString();

        String command = String.format(
            "give %s addictives:baggie[addictives:baggiecontent=[{item:{id:\"%s\",count:%d},slot:0}]] 1",
            player.getName().getString(),
            itemName,
            count
        );

        AnyBaggies.LOGGER.info("Running command: /{}", command);

        source.getServer()
            .getCommands()
            .performPrefixedCommand(
                source.getServer().createCommandSourceStack(),
                command
            );

        int result = 1;

        if (result > 0) {
            source.sendSuccess(() -> Component.literal(
                "§aGiven baggie with §e" +
                count + "x " + itemName
            ), false);
        } else {
            source.sendFailure(Component.literal(
                "§cFailed to create baggie."
            ));
        }

        return result;
    }
}