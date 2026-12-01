package com.w1z4r_d.residuum.api;

import com.w1z4r_d.residuum.ResiduumConfig;
import com.w1z4r_d.residuum.Settings;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Predicate;

/**
 * What another mod can tell Residuum, and ask it. Everything here is static and safe to call at any time from client
 * code, before or after Residuum has started: what is added is kept and used from then on. A mod that should also work
 * without Residuum calls it from a class of its own that is only loaded when Residuum is installed, or by reflection
 * (see the README's Addons section).
 */
public final class ResiduumApi {
    /** Raised whenever something is added here; nothing is ever taken away or changed in meaning. */
    public static final int VERSION = 1;

    /** Where feet sink into snow that Residuum does not know of: a top, at x, z at or just under y, or NaN for none. */
    @FunctionalInterface
    public interface SnowSurface {
        double top(Level level, double x, double y, double z);
    }

    /** A folder of PNGs to show in the texture editor, under a heading of their own. */
    public record TextureSet(String namespace, String folder, String title) {
    }

    private static final List<TextureSet> TEXTURES = new CopyOnWriteArrayList<>();
    private static final List<SnowSurface> SNOW = new CopyOnWriteArrayList<>();
    private static final List<Predicate<BlockState>> GLASS = new CopyOnWriteArrayList<>();

    private ResiduumApi() {
    }

    /**
     * Shows the PNGs right in namespace:folder (such as "textures/overlay/") in Residuum's texture editor under title,
     * to draw on, save into the custom resource pack, and take along in presets and exported packs. Subfolders named
     * by a number (32/, 64/: the same textures for bigger packs) travel with them in packs.
     */
    public static void addTextures(String namespace, String folder, String title) {
        String f = folder.endsWith("/") ? folder : folder + "/";
        if (TEXTURES.stream().noneMatch(t -> t.namespace().equals(namespace) && t.folder().equals(f))) {
            TEXTURES.add(new TextureSet(namespace, f, title));
        }
    }

    /** Lets players and mobs leave Residuum's footprints in snow this mod draws (caps on fences, snow no block holds). */
    public static void addSnowSurface(SnowSurface surface) {
        SNOW.add(surface);
    }

    /** Counts blocks as glass for fog, frost and the rest, besides glass, panes and the c:glass_blocks/panes tags. */
    public static void addGlass(Predicate<BlockState> glass) {
        GLASS.add(glass);
    }

    /**
     * Whether a Residuum effect is on now, by its setting's key as in the settings file and the language file
     * ("footprints", "fireflies", "condensation" and so on), Residuum's master switch included. Also false where Residuum
     * leaves the effect to another mod (Weather Glass, Interactive Foliage, Soft Imprints). Unknown keys are false.
     */
    public static boolean isOn(String setting) {
        ResiduumConfig c = ResiduumConfig.get();
        if (setting.equals("footprints")) {
            return c.printsOn();
        }
        return c.enabled && Settings.find(setting) instanceof Settings.Toggle t && t.get().apply(c);
    }

    // --- For Residuum itself ---

    public static List<TextureSet> textures() {
        return TEXTURES;
    }

    /** The highest snow top any addon has at x, z at or just under y; NaN for none. */
    public static double snowTop(Level level, double x, double y, double z) {
        double best = Double.NaN;
        for (SnowSurface s : SNOW) {
            double top = s.top(level, x, y, z);
            if (!Double.isNaN(top) && (Double.isNaN(best) || top > best)) {
                best = top;
            }
        }
        return best;
    }

    public static boolean hasSnow() {
        return !SNOW.isEmpty();
    }

    public static boolean glass(BlockState state) {
        for (Predicate<BlockState> g : GLASS) {
            if (g.test(state)) {
                return true;
            }
        }
        return false;
    }
}
