package com.w1z4r_d.residuum.compat;

import com.mojang.blaze3d.vertex.PoseStack;
import java.util.function.BiConsumer;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;

/** What only Fabric does, for this Minecraft version (mc261): registering keys, the level render hook, model wrapping. */
public final class FabricHooks {
    private FabricHooks() {
    }

    public static KeyMapping registerKey(KeyMapping key) {
        return KeyMappingHelper.registerKeyMapping(key);
    }

    public static void onLevelRender(BiConsumer<PoseStack, SubmitNodeCollector> callback) {
        LevelRenderEvents.COLLECT_SUBMITS.register(context -> callback.accept(context.poseStack(), context.submitNodeCollector()));
    }

    /**
     * Wraps the models of the plants that lie down when walked through (see Trampling), so they bend as the chunk is
     * meshed. In a phase of its own just before the default one, so it is inside other mods' wrappers: one that looks
     * a state's model up again and takes off only its own wrapping (Winter Coat's) would otherwise find this one round
     * its own and call itself without end. Not in the override phase: there it stops Soft Imprints' chunks from showing
     * blocks placed after they were first built.
     */
    public static void registerTrampling() {
        net.fabricmc.fabric.api.client.model.loading.v1.ModelLoadingPlugin.register(plugin -> {
            var event = plugin.modifyBlockModelAfterBake();
            event.addPhaseOrdering(TRAMPLE_PHASE, net.fabricmc.fabric.api.client.model.loading.v1.ModelModifier.DEFAULT_PHASE);
            event.register(TRAMPLE_PHASE, (model, context) ->
                    com.w1z4r_d.residuum.render.Trampling.bends(context.state()) ? new Trampled(model) : model);
        });
    }

    private static final net.minecraft.resources.Identifier TRAMPLE_PHASE =
            net.minecraft.resources.Identifier.fromNamespaceAndPath("residuum", "trample");

    private static final class Trampled extends net.fabricmc.fabric.api.client.model.loading.v1.wrapper.WrapperBlockStateModel {
        Trampled(net.minecraft.client.renderer.block.dispatch.BlockStateModel model) {
            super(model);
        }

        @Override
        public void emitQuads(net.fabricmc.fabric.api.client.renderer.v1.mesh.QuadEmitter emitter, net.minecraft.client.renderer.block.BlockAndTintGetter view, net.minecraft.core.BlockPos pos, BlockState state,
                              RandomSource random, java.util.function.Predicate<Direction> cullTest) {
            boolean upper = state.hasProperty(net.minecraft.world.level.block.state.properties.BlockStateProperties.DOUBLE_BLOCK_HALF)
                    && state.getValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.DOUBLE_BLOCK_HALF)
                    == net.minecraft.world.level.block.state.properties.DoubleBlockHalf.UPPER;
            int bend = com.w1z4r_d.residuum.render.Trampling.bend(pos, upper);
            if (bend == 0) {
                super.emitQuads(emitter, view, pos, state, random, cullTest);
                return;
            }
            long seed = (upper ? pos.below() : pos).asLong();
            float[] xyz = new float[3];
            emitter.pushTransform(quad -> {
                for (int i = 0; i < 4; i++) {
                    xyz[0] = quad.x(i);
                    xyz[1] = quad.y(i);
                    xyz[2] = quad.z(i);
                    com.w1z4r_d.residuum.render.Trampling.bendVertex(xyz, bend, upper, seed);
                    quad.pos(i, xyz[0], xyz[1], xyz[2]);
                }
                return true;
            });
            try {
                super.emitQuads(emitter, view, pos, state, random, cullTest);
            } finally {
                emitter.popTransform();
            }
        }

        /** Never the same as another plant's: a bent one is not straight, and which are bent changes as you walk. */
        @Override
        public Object createGeometryKey(net.minecraft.client.renderer.block.BlockAndTintGetter view, net.minecraft.core.BlockPos pos, BlockState state, RandomSource random) {
            return null;
        }
    }
}
