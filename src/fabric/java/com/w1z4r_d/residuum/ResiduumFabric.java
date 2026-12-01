package com.w1z4r_d.residuum;

import com.w1z4r_d.residuum.compat.FabricHooks;
import com.w1z4r_d.residuum.glass.GlassTracker;
import com.w1z4r_d.residuum.render.OverlayRenderer;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientChunkEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.world.InteractionResult;

/** Fabric's entry point: hooks the mod into Fabric's events. */
public class ResiduumFabric implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        ResiduumClient.init();
        ResiduumClient.keys().forEach(FabricHooks::registerKey);
        ClientTickEvents.END_CLIENT_TICK.register(ResiduumClient::tick);
        FabricHooks.onLevelRender(OverlayRenderer::render);
        FabricHooks.registerTrampling();
        ClientChunkEvents.CHUNK_LOAD.register((world, chunk) -> GlassTracker.INSTANCE.onChunkLoad(chunk));
        // Visual only: the click still goes through to vanilla when nothing was wiped
        UseBlockCallback.EVENT.register((player, level, hand, hit) ->
                ResiduumClient.wipe(player, level, hand, hit) ? InteractionResult.SUCCESS : InteractionResult.PASS);
    }
}
