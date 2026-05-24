package com.anybag.anybaggies;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.ResourceLocationArgument;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;

public class BagCommand {

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(
            Commands.literal("bag")
                .then(
                    Commands.argument("item", ResourceLocationArgument.id())
                        .executes(ctx -> giveBag(
                            ctx,
                            ResourceLocationArgument.getId(ctx, "item").toString(),
                            1
                        ))
                        .then(
                            Commands.argument("count", IntegerArgumentType.integer(1, 64))
                                .executes(ctx -> giveBag(
                                    ctx,
                                    ResourceLocationArgument.getId(ctx, "item").toString(),
                                    IntegerArgumentType.getInteger(ctx, "count")
                                ))
                        )
                )
        );
    }

    private static int giveBag(
            CommandContext<CommandSourceStack> ctx,
            String itemName,
            int count) throws CommandSyntaxException {

        CommandSourceStack source = ctx.getSource();
        ServerPlayer player = source.getPlayerOrException();

        // Validate item exists
        ResourceLocation itemId = ResourceLocation.parse(itemName);

        if (!BuiltInRegistries.ITEM.containsKey(itemId)) {
            source.sendFailure(Component.literal(
                "Unknown item: " + itemName
            ));
            return 0;
        }

        // Check addictives mod baggie exists
        ResourceLocation baggieId = ResourceLocation.parse("addictives:baggie");

        if (!BuiltInRegistries.ITEM.containsKey(baggieId)) {
            source.sendFailure(Component.literal(
                "Addictives mod is not loaded!"
            ));
            return 0;
        }

        // EXACT command syntax that already works manually
        String command = String.format(
            "give %s addictives:baggie[addictives:baggiecontent=[{item:{id:\"%s\",count:%d},slot:0}]] 1",
            player.getName().getString(),
            itemName,
            count
        );

        AnyBaggies.LOGGER.info("Running command: /{}", command);

        // Execute as server console/operator
        source.getServer()
            .getCommands()
            .performPrefixedCommand(
                source.getServer().createCommandSourceStack(),
                command
            );

        // performPrefixedCommand returns void, so assume success if no exception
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