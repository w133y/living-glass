package com.w1z4r_d.residuum;

import com.w1z4r_d.residuum.glass.GlassTracker;
import com.w1z4r_d.residuum.gui.ResiduumConfigScreen;
import com.w1z4r_d.residuum.render.OverlayRenderer;
import com.w1z4r_d.residuum.render.Trampling;
import net.minecraft.client.Minecraft;
import net.minecraft.world.InteractionResult;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.event.SubmitCustomGeometryEvent;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.level.ChunkEvent;

/** NeoForge's entry point: hooks the mod into NeoForge's events. */
@Mod(value = ResiduumClient.MOD_ID, dist = Dist.CLIENT)
public final class ResiduumNeoForge {
    public ResiduumNeoForge(IEventBus modBus, ModContainer container) {
        ResiduumClient.init();
        modBus.addListener((RegisterKeyMappingsEvent e) -> ResiduumClient.keys().forEach(e::register));
        // The plants that lie down when walked through get a model that bends them as the chunk is meshed
        modBus.addListener((ModelEvent.ModifyBakingResult e) -> e.getBakingResult().blockStateModels()
                .replaceAll((state, model) -> Trampling.bends(state) ? new TrampledModel(model) : model));
        container.registerExtensionPoint(IConfigScreenFactory.class, (mod, parent) -> new ResiduumConfigScreen(parent));

        NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post e) -> ResiduumClient.tick(Minecraft.getInstance()));
        NeoForge.EVENT_BUS.addListener((SubmitCustomGeometryEvent e) ->
                OverlayRenderer.render(e.getPoseStack(), e.getSubmitNodeCollector()));
        NeoForge.EVENT_BUS.addListener((ChunkEvent.Load e) -> {
            if (e.getLevel().isClientSide()) {
                GlassTracker.INSTANCE.onChunkLoad(e.getChunk());
            }
        });
        // Visual only: the click still goes through to vanilla when nothing was wiped
        NeoForge.EVENT_BUS.addListener((PlayerInteractEvent.RightClickBlock e) -> {
            if (ResiduumClient.wipe(e.getEntity(), e.getLevel(), e.getHand(), e.getHitVec())) {
                e.setCanceled(true);
                e.setCancellationResult(InteractionResult.SUCCESS);
            }
        });
    }
}
