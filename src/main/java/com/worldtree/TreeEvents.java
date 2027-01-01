package com.worldtree;

import com.mojang.brigadier.context.CommandContext;
import java.util.Comparator;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;

public final class TreeEvents {

    static void onLevelTick(LevelTickEvent.Post event) {
        if (!(event.getLevel() instanceof ServerLevel level)) return;
        TreeData data = TreeData.get(level);
        boolean check = level.getGameTime() % 100 == 0;

        // A tree whose base has been chopped out stops being a tree.
        if (check && data.trees.removeIf(t -> {
            boolean felled = level.isLoaded(t.origin) && !level.getBlockState(t.origin).is(Palette.of(t.species).logs());
            if (felled) {
                t.lights.all().forEach(data.fading::add);
                t.barkLights.all().forEach(data.fading::add);
            }
            return felled;
        })) {
            data.setDirty();
        }
        data.fadeOneLight(level);
        for (WorldTree tree : data.trees) {
            if (check && tree.isFed() && level.isLoaded(tree.origin)) tree.countWater(level);
            if (tree.tick(level)) data.setDirty();
            tree.bloom(level);
            if (tree.lights.tick(level, tree) | tree.barkLights.tick(level, tree)) data.setDirty();
        }
        if (level.getGameTime() % 20 == 0) TreeEffects.sync(level, data);
    }

    /** Right-click the base: bone meal feeds it (sneak for the whole stack), empty hand reads it. */
    static void onRightClick(PlayerInteractEvent.RightClickBlock event) {
        if (!(event.getLevel() instanceof ServerLevel level)) return;
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        if (!level.getBlockState(event.getPos()).is(BlockTags.LOGS)) return;

        ItemStack stack = event.getItemStack();
        boolean feeding = stack.is(Items.BONE_MEAL);
        boolean reading = stack.isEmpty() && event.getHand() == InteractionHand.MAIN_HAND;
        if (!feeding && !reading) return;

        TreeData data = TreeData.get(level);
        WorldTree tree = data.trunkAt(event.getPos());
        if (tree == null || !level.getBlockState(event.getPos()).is(Palette.of(tree.species).logs())) return;

        if (feeding) {
            int used = tree.feed(player.isShiftKeyDown() ? stack.getCount() : 1);
            if (used > 0) {
                stack.consume(used, player);
                data.setDirty();
                level.levelEvent(1505, event.getPos(), 15); // bone meal sparkles
                player.swing(event.getHand(), true);
            }
        }
        tree.countWater(level);
        TreeEffects.sync(level, data); // so the veins flare up straight away
        player.displayClientMessage(status(tree), true);
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.SUCCESS);
    }

    private static Component status(WorldTree tree) {
        if (tree.isMature()) return Component.literal("Yggdrasil stands fully grown.");
        int next = tree.nextTier();
        String text = "Tier " + tree.tier
                + " | Bone meal " + tree.bonemeal + "/" + Tiers.bonemeal(next)
                + " | Water " + tree.water + "/" + Tiers.water(next)
                + " within " + Tiers.waterRadius(next) + " blocks";
        if (tree.isFed()) {
            text += tree.hasWater() || tree.forced
                    ? " | Growing " + tree.progress * 100 / Tiers.growthTicks(next) + "%"
                    : " | Thirsty";
        }
        return Component.literal(text);
    }

    /** /yggdrasil finish: for testing, instantly fills the nearest tree's next growth. */
    static void onCommands(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("yggdrasil")
                .requires(source -> source.hasPermission(2))
                .then(Commands.literal("finish").executes(TreeEvents::finish)));
    }

    private static int finish(CommandContext<CommandSourceStack> context) {
        CommandSourceStack source = context.getSource();
        ServerLevel level = source.getLevel();
        BlockPos here = BlockPos.containing(source.getPosition());
        TreeData data = TreeData.get(level);
        WorldTree tree = data.trees.stream()
                .filter(t -> !t.isMature())
                .min(Comparator.comparingDouble(t -> t.origin.distSqr(here)))
                .orElse(null);
        if (tree == null) {
            source.sendFailure(Component.literal("No growing world tree in this dimension."));
            return 0;
        }
        tree.bonemeal = Tiers.bonemeal(tree.nextTier());
        tree.progress = Tiers.growthTicks(tree.nextTier());
        tree.forced = true;
        data.setDirty();
        source.sendSuccess(() -> Component.literal("Growing to tier " + tree.nextTier()), false);
        return 1;
    }

    private TreeEvents() {}
}
