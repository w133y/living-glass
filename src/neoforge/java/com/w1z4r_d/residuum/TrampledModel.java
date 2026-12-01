package com.w1z4r_d.residuum;

import com.w1z4r_d.residuum.render.Trampling;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.neoforged.neoforge.client.model.DelegateBlockStateModel;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;

/** A plant's model that bends its quads the way Trampling says, as the chunk is meshed: NeoForge's side of it. */
final class TrampledModel extends DelegateBlockStateModel {
    TrampledModel(BlockStateModel delegate) {
        super(delegate);
    }

    @Override
    public void collectParts(BlockAndTintGetter level, BlockPos pos, BlockState state, RandomSource random, List<BlockStateModelPart> parts) {
        boolean upper = state.hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF)
                && state.getValue(BlockStateProperties.DOUBLE_BLOCK_HALF) == DoubleBlockHalf.UPPER;
        int bend = Trampling.bend(pos, upper);
        if (bend == 0) {
            super.collectParts(level, pos, state, random, parts);
            return;
        }
        List<BlockStateModelPart> own = new ArrayList<>();
        super.collectParts(level, pos, state, random, own);
        long seed = (upper ? pos.below() : pos).asLong();
        for (BlockStateModelPart part : own) {
            parts.add(new Bent(part, bend, upper, seed));
        }
    }

    /** One part of the plant's model, its quads bent. */
    private record Bent(BlockStateModelPart part, int bend, boolean upper, long seed) implements BlockStateModelPart {
        @Override
        public List<BakedQuad> getQuads(Direction direction) {
            List<BakedQuad> quads = part.getQuads(direction);
            List<BakedQuad> bent = new ArrayList<>(quads.size());
            float[] xyz = new float[3];
            for (BakedQuad q : quads) {
                Vector3f[] p = new Vector3f[4];
                for (int i = 0; i < 4; i++) {
                    xyz[0] = q.position(i).x();
                    xyz[1] = q.position(i).y();
                    xyz[2] = q.position(i).z();
                    Trampling.bendVertex(xyz, bend, upper, seed);
                    p[i] = new Vector3f(xyz[0], xyz[1], xyz[2]);
                }
                bent.add(new BakedQuad(p[0], p[1], p[2], p[3], q.packedUV0(), q.packedUV1(), q.packedUV2(), q.packedUV3(),
                        q.direction(), q.materialInfo(), q.bakedNormals(), q.bakedColors()));
            }
            return bent;
        }

        @Override
        @SuppressWarnings("deprecation")
        public boolean useAmbientOcclusion() {
            return part.useAmbientOcclusion();
        }

        @Override
        public net.minecraft.client.resources.model.sprite.Material.Baked particleMaterial() {
            return part.particleMaterial();
        }

        @Override
        public int materialFlags() {
            return part.materialFlags();
        }
    }
}
