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
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.IntTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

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
                    Commands.argument("item", StringArgumentType.greedyString())
                        .suggests(BagCommand::suggestItems)
                        .executes(ctx ->
                            giveBag(ctx, StringArgumentType.getString(ctx, "item"), 1)
                        )
                )
        );
        
        // Register with count separately since greedyString eats everything
        // We use a word string for item so count can follow
        dispatcher.register(
            Commands.literal("bag")
                .then(
                    Commands.argument("item", StringArgumentType.word())
                        .suggests(BagCommand::suggestItems)
                        .then(
                            Commands.argument("count", IntegerArgumentType.integer(1, 64))
                                .executes(ctx -> giveBag(
                                    ctx,
                                    StringArgumentType.getString(ctx, "item"),
                                    IntegerArgumentType.getInteger(ctx, "count")
                                ))
                        )
                        .executes(ctx ->
                            giveBag(ctx, StringArgumentType.getString(ctx, "item"), 1)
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

        // ── 3. Build the ItemStack with correct NBT ────────────────────────
        //
        // Target NBT (mirrors the /give command):
        //
        //  addictives:baggiecontent = [
        //    { item: { id: "minecraft:apple", count: 1 }, slot: 0 }
        //  ]
        //
        Item baggieItem = BuiltInRegistries.ITEM.get(baggieRl);
        ItemStack baggie = new ItemStack(baggieItem, 1);

        // Build inner item compound  { id: "...", count: N }
        CompoundTag itemCompound = new CompoundTag();
        itemCompound.putString("id", itemName);
        itemCompound.putInt("count", count);

        // Build slot entry  { item: {...}, slot: 0 }
        CompoundTag slotCompound = new CompoundTag();
        slotCompound.put("item", itemCompound);
        slotCompound.putInt("slot", 0);

        // Build the list
        ListTag contentList = new ListTag();
        contentList.add(slotCompound);

        // Root tag that gets merged onto the item
        CompoundTag rootTag = new CompoundTag();
        rootTag.put("addictives:baggiecontent", contentList);

        // In 1.21.1 ItemStack still has a tag field used for serialisation of
        // unknown / cross-mod components.  setTag() is the correct hook here.
        baggie.setTag(rootTag);

        // ── 4. Hand the baggie to the player ──────────────────────────────
        boolean inserted = player.getInventory().add(baggie);
        if (!inserted) {
            // Inventory full – drop it at the player's position
            player.drop(baggie, false);
            source.sendSuccess(() -> Component.literal(
                "§aInventory full – dropped a baggie containing §e" +
                count + "x " + itemName + " §anear you."
            ), false);
        } else {
            source.sendSuccess(() -> Component.literal(
                "§aGiven a baggie containing §e" +
                count + "x " + itemName + " §ato §e" +
                player.getName().getString() + "§a."
            ), true);
        }

        return 1;
    }
}