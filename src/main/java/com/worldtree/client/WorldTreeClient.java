package com.worldtree.client;

import com.worldtree.TreeEffects;
import com.worldtree.YggdrasilMod;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.ParticleProvider;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.SimpleParticleType;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterParticleProvidersEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.common.NeoForge;

/** Client side of the mod: keeps one {@link TreeGlow} per tree and draws the effects around it. */
@Mod(value = YggdrasilMod.MODID, dist = Dist.CLIENT)
public final class WorldTreeClient {
    static SpriteSet motes, runes, frost, petals;

    private final List<TreeGlow> trees = new ArrayList<>();
    private final List<LightRing> rings = new ArrayList<>();
    private final Atmosphere atmosphere = new Atmosphere();
    private final GlowGrass grass = new GlowGrass();
    private TreeEffects.Trees shown;

    public WorldTreeClient(IEventBus modBus) {
        modBus.addListener(this::registerParticles);
        NeoForge.EVENT_BUS.addListener(this::onTick);
        NeoForge.EVENT_BUS.addListener(this::onRender);
        NeoForge.EVENT_BUS.addListener(this::onLogout);
        NeoForge.EVENT_BUS.addListener(atmosphere::onFogColor);
        NeoForge.EVENT_BUS.addListener(atmosphere::onFog);
    }

    private void registerParticles(RegisterParticleProvidersEvent event) {
        event.registerSpriteSet(YggdrasilMod.MOTE.get(), sprites -> provider(motes = sprites));
        event.registerSpriteSet(YggdrasilMod.RUNE.get(), sprites -> provider(runes = sprites));
        event.registerSpriteSet(YggdrasilMod.FROST.get(), sprites -> provider(frost = sprites));
        event.registerSpriteSet(YggdrasilMod.PETAL.get(), sprites -> provider(petals = sprites));
        event.registerSpriteSet(YggdrasilMod.WISP.get(), WorldTreeClient::wisp);
    }

    /** The visible part of a light under the canopy, in its tree's sap colour. */
    private static ParticleProvider<SimpleParticleType> wisp(SpriteSet sprites) {
        return (type, level, x, y, z, kind, dy, dz) -> {
            Mood[] moods = Mood.values();
            Mood mood = moods[Math.clamp((int) kind, 0, moods.length - 1)];
            return new GlowParticle(level, x, y, z, sprites).color(mood.sap).size(0.16f).sway(0.0008f).lasting(80);
        };
    }

    /** Only used by the /particle command; the effects set up their own particles. */
    private static ParticleProvider<SimpleParticleType> provider(SpriteSet sprites) {
        return (type, level, x, y, z, dx, dy, dz) -> new GlowParticle(level, x, y, z, sprites).moving(dx, dy, dz);
    }

    private void onTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null || mc.player == null || mc.isPaused()) return;

        if (shown != TreeEffects.received) update(TreeEffects.received);
        for (TreeEffects.TierUp up; (up = TreeEffects.receivedTierUps.poll()) != null; ) {
            LightRing ring = new LightRing(up);
            ring.playSounds(level, mc.player);
            rings.add(ring);
        }
        rings.removeIf(LightRing::tick);
        boolean here = shown != null && shown.dimension() == level.dimension();
        atmosphere.tick(mc, level, here ? trees : List.of());
        grass.tick(level, mc.player.blockPosition(), here ? trees : List.of());
        if (!here) return;
        for (TreeGlow tree : trees) {
            tree.tick(level);
            Mood.of(tree.view.species()).tick(mc, level, tree);
        }
    }

    private void update(TreeEffects.Trees next) {
        List<TreeGlow> old = new ArrayList<>(trees);
        boolean sameDimension = shown != null && shown.dimension() == next.dimension();
        trees.clear();
        for (TreeEffects.View view : next.views()) {
            TreeGlow tree = null;
            for (TreeGlow o : old) {
                if (sameDimension && o.view.origin().equals(view.origin()) && o.view.seed() == view.seed()) tree = o;
            }
            if (tree == null) tree = new TreeGlow(view);
            else tree.update(view);
            trees.add(tree);
        }
        shown = next;
    }

    private void onRender(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_WEATHER) return;
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null || trees.isEmpty() && rings.isEmpty()) return;
        Glow glow = new Glow(event);
        if (shown != null && shown.dimension() == level.dimension()) {
            for (TreeGlow tree : trees) tree.render(glow, level);
            grass.render(glow, level.getGameTime() % (TreeGlow.BEAT * 1000L) + glow.partialTick, night(level));
        }
        for (LightRing ring : rings) ring.render(glow, level);
        glow.finish();
    }

    private void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        trees.clear();
        rings.clear();
        atmosphere.clear();
        grass.clear();
        shown = null;
        TreeEffects.received = null;
        TreeEffects.receivedTierUps.clear();
    }

    /** 0 by day, 1 at night, with a soft change at dusk and dawn. */
    static float night(ClientLevel level) {
        float time = level.getDayTime() % 24_000;
        return Math.clamp(Math.min((time - 12_300) / 1_200, (23_700 - time) / 1_200), 0f, 1f);
    }

    static double flatDistance(BlockPos origin, double x, double z) {
        return Math.hypot(x - origin.getX() - 0.5, z - origin.getZ() - 0.5);
    }
}
