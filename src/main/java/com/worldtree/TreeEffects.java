package com.worldtree;

import java.util.ArrayDeque;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.WeakHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.codec.NeoForgeStreamCodecs;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

/** Tells clients about the trees. Everything they draw from it lives in the client package. */
public final class TreeEffects {
    /** Blocks per tick that the tier-up ring travels. */
    public static final double RING_SPEED = 0.6;

    public enum Vigor { RESTING, THIRSTY, GROWING, MATURE }

    /** What a client needs to know about one tree. */
    public record View(BlockPos origin, Species species, long seed, int tier, int bonemeal, Vigor vigor) {
        static final StreamCodec<FriendlyByteBuf, View> CODEC = StreamCodec.composite(
                BlockPos.STREAM_CODEC, View::origin,
                NeoForgeStreamCodecs.enumCodec(Species.class), View::species,
                ByteBufCodecs.VAR_LONG, View::seed,
                ByteBufCodecs.VAR_INT, View::tier,
                ByteBufCodecs.VAR_INT, View::bonemeal,
                NeoForgeStreamCodecs.enumCodec(Vigor.class), View::vigor,
                View::new);
    }

    /** Every tree in the player's dimension. */
    public record Trees(ResourceKey<Level> dimension, List<View> views) implements CustomPacketPayload {
        static final Type<Trees> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(WorldTreeMod.MODID, "trees"));
        static final StreamCodec<FriendlyByteBuf, Trees> CODEC = StreamCodec.composite(
                ResourceKey.streamCodec(Registries.DIMENSION), Trees::dimension,
                View.CODEC.apply(ByteBufCodecs.list()), Trees::views,
                Trees::new);

        @Override
        public Type<Trees> type() { return TYPE; }
    }

    /** One tree has just finished growing into {@code tier}. */
    public record TierUp(BlockPos origin, Species species, int tier) implements CustomPacketPayload {
        static final Type<TierUp> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(WorldTreeMod.MODID, "tier_up"));
        static final StreamCodec<FriendlyByteBuf, TierUp> CODEC = StreamCodec.composite(
                BlockPos.STREAM_CODEC, TierUp::origin,
                NeoForgeStreamCodecs.enumCodec(Species.class), TierUp::species,
                ByteBufCodecs.VAR_INT, TierUp::tier,
                TierUp::new);

        @Override
        public Type<TierUp> type() { return TYPE; }
    }

    // Filled on the client's main thread and read by its tick. Kept here, free of client classes,
    // so that a dedicated server can load this file.
    public static Trees received;
    public static final Queue<TierUp> receivedTierUps = new ArrayDeque<>();

    private static final Map<ServerPlayer, Trees> SENT = new WeakHashMap<>();

    static void register(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar registrar = event.registrar("1");
        registrar.playToClient(Trees.TYPE, Trees.CODEC, (payload, context) -> received = payload);
        registrar.playToClient(TierUp.TYPE, TierUp.CODEC, (payload, context) -> receivedTierUps.add(payload));
    }

    /** Sends the trees to each player who has not already got this exact list. */
    static void sync(ServerLevel level, TreeData data) {
        if (level.players().isEmpty()) return;
        Trees now = new Trees(level.dimension(), data.trees.stream().map(WorldTree::view).toList());
        for (ServerPlayer player : level.players()) {
            if (!now.equals(SENT.put(player, now))) PacketDistributor.sendToPlayer(player, now);
        }
    }

    static void tierUp(ServerLevel level, WorldTree tree) {
        PacketDistributor.sendToPlayersInDimension(level, new TierUp(tree.origin, tree.species, tree.tier));
        if (tree.isMature()) {
            Component message = Component.translatable("message.worldtree.awakened");
            level.players().forEach(player -> player.sendSystemMessage(message));
        }
    }

    /** How far the tier-up ring rolls before it fades out. */
    public static double ringRadius(Species species, int tier) {
        return species.rootLength(tier) * 1.3 + 4;
    }

    private TreeEffects() {}
}
