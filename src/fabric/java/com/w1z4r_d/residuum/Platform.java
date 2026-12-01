package com.w1z4r_d.residuum;

import net.fabricmc.fabric.api.tag.convention.v2.ConventionalBiomeTags;
import net.fabricmc.fabric.api.tag.convention.v2.ConventionalBlockTags;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Block;

import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;

/** What the mod asks of its loader, here Fabric; NeoForge has a class of the same name. */
public final class Platform {
    public static final TagKey<Block> ORES = ConventionalBlockTags.ORES;
    public static final TagKey<Biome> BADLANDS = ConventionalBiomeTags.IS_BADLANDS;
    public static final TagKey<Biome> DESERT = ConventionalBiomeTags.IS_DESERT;

    private Platform() {
    }

    public static Path configDir() {
        return FabricLoader.getInstance().getConfigDir();
    }

    public static boolean isModLoaded(String id) {
        return FabricLoader.getInstance().isModLoaded(id);
    }

    public static boolean isDev() {
        return FabricLoader.getInstance().isDevelopmentEnvironment();
    }

    /** This mod's version, with the Minecraft version after the plus sign. */
    public static String version() {
        return FabricLoader.getInstance().getModContainer(ResiduumClient.MOD_ID)
                .map(mod -> mod.getMetadata().getVersion().getFriendlyString()).orElse("");
    }

    /** Every installed mod: its id, and the name it goes by. */
    public static Map<String, String> mods() {
        Map<String, String> mods = new LinkedHashMap<>();
        for (var mod : FabricLoader.getInstance().getAllMods()) {
            mods.put(mod.getMetadata().getId(), mod.getMetadata().getName());
        }
        return mods;
    }
}
