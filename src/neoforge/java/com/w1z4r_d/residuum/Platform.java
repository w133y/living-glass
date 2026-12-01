package com.w1z4r_d.residuum;

import net.minecraft.tags.TagKey;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Block;
import net.neoforged.fml.ModList;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.common.Tags;

import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;

/** What the mod asks of its loader, here NeoForge; Fabric has a class of the same name. */
public final class Platform {
    public static final TagKey<Block> ORES = Tags.BlockItems.ORES.block();
    public static final TagKey<Biome> BADLANDS = Tags.Biomes.IS_BADLANDS;
    public static final TagKey<Biome> DESERT = Tags.Biomes.IS_DESERT;

    private Platform() {
    }

    public static Path configDir() {
        return FMLPaths.CONFIGDIR.get();
    }

    public static boolean isModLoaded(String id) {
        return ModList.get().isLoaded(id);
    }

    public static boolean isDev() {
        return !FMLEnvironment.isProduction();
    }

    /** This mod's version, with the Minecraft version after the plus sign. */
    public static String version() {
        return ModList.get().getModContainerById(ResiduumClient.MOD_ID)
                .map(mod -> mod.getModInfo().getVersion().toString()).orElse("");
    }

    /** Every installed mod: its id, and the name it goes by. */
    public static Map<String, String> mods() {
        Map<String, String> mods = new LinkedHashMap<>();
        for (var mod : ModList.get().getMods()) {
            mods.put(mod.getModId(), mod.getDisplayName());
        }
        return mods;
    }
}
