package com.anybag.anybaggies;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;

import java.util.concurrent.CompletableFuture;

public class BagCommand {

    /**
     * Registers the /bag command.
     * Usage:
     *   /bag <item_id>           - gives a baggie with 1 of that item
     *   /bag <item_id> <count>   - gives a baggie with <count> of that item
     */
    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(
            Commands.literal("bag")
                .then(
                    Commands.argument("item", StringArgumentType.word())
                        .suggests(BagCommand::suggestItems)
                        .executes(ctx ->
                            giveBag(ctx, StringArgumentType.getString(ctx, "item"), 1)
                        )
                        .then(
                            Commands.argument("count", IntegerArgumentType.integer(1, 64))
                                .executes(ctx -> giveBag(
                                    ctx,
                                    StringArgumentType.getString(ctx, "item"),
                                    IntegerArgumentType.getInteger(ctx, "count")
                                ))
                        )
                )
        );
    }

    private static CompletableFuture<Suggestions> suggestItems(
            CommandContext<CommandSourceStack> ctx,
            SuggestionsBuilder builder) {

        String remaining = builder.getRemaining().toLowerCase();

        BuiltInRegistries.ITEM.keySet().forEach(rl -> {
            String id = rl.toString();
            if (id.startsWith(remaining) || id.contains(remaining)) {
                builder.suggest(id);
            }
        });

        return builder.buildFuture();
    }

    private static int giveBag(
            CommandContext<CommandSourceStack> ctx,
            String itemName,
            int count) throws CommandSyntaxException {

        CommandSourceStack source = ctx.getSource();
        ServerPlayer player = source.getPlayerOrException();

        // ── 1. Validate the resource location ──────────────────────────────
        ResourceLocation itemId;
        try {
            itemId = ResourceLocation.parse(itemName);
        } catch (Exception e) {
            source.sendFailure(Component.literal(
                "§cInvalid item name: §e" + itemName +
                "§c. Expected format: §enamespace:item §c(e.g. §eminecraft:apple§c)"
            ));
            return 0;
        }

        if (!BuiltInRegistries.ITEM.containsKey(itemId)) {
            source.sendFailure(Component.literal(
                "§cUnknown item: §e" + itemName +
                "§c. Make sure the mod is installed and the name is spelled correctly."
            ));
            return 0;
        }

        // ── 2. Make sure the Addictives mod baggie exists ──────────────────
        ResourceLocation baggieRl = ResourceLocation.parse("addictives:baggie");
        if (!BuiltInRegistries.ITEM.containsKey(baggieRl)) {
            source.sendFailure(Component.literal(
                "§cThe §eAddictives §cmod does not appear to be loaded. " +
                "Please install it alongside AnyBaggies."
            ));
            return 0;
        }

        // ── 3. Build the /give command string and execute it ───────────────
        //
        // This perfectly replicates what you were doing manually:
        // /give player addictives:baggie[addictives:baggiecontent=[{item:{id:"minecraft:apple",count:1},slot:0}]] 1
        //
        // count here is the count of items INSIDE the bag, the bag itself is always 1
        String playerName = player.getName().getString();
        String giveCommand = String.format(
            "give %s addictives:baggie[addictives:baggiecontent=[{item:{id:\"%s\",count:%d},slot:0}]] 1",
            playerName,
            itemName,
            count
        );

        AnyBaggies.LOGGER.info("AnyBaggies executing: /{}", giveCommand);

        // Run it with operator level permissions (4 = op level)
        // silentOutput = true so the vanilla give message doesn't also appear
        int result = source.getServer()
            .getCommands()
            .getDispatcher()
            .execute(giveCommand, source.getServer().createCommandSourceStack());

        if (result > 0) {
            source.sendSuccess(() -> Component.literal(
                "§aGiven a baggie containing §e" +
                count + "x " + itemName + " §ato §e" +
                playerName + "§a."
            ), false);
        } else {
            source.sendFailure(Component.literal(
                "§cSomething went wrong giving the baggie. " +
                "Check that Addictives mod is installed correctly."
            ));
        }

        return result;
    }
}