package com.w1z4r_d.residuum.assets;

import com.w1z4r_d.residuum.api.ResiduumApi;
import net.minecraft.client.Minecraft;
import net.minecraft.server.packs.resources.Resource;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * The textures the editor offers: the mod's own overlays, and those addons add (see ResiduumApi.addTextures). Frost and
 * condensation come as 16 frame shapes (and frost in 4 growth stages) and outside ice in 4 stages; of those the editor
 * shows one picture, the window framed all round and fully grown, and works out the rest from it (see outputs).
 */
public final class Textures {
    public static final String OVERLAY = "textures/overlay/";
    /** How far in from the frame frost has grown at each stage, in pixels; at the last, all of it. */
    private static final float[] REACH = {3.5f, 6.5f, 9.5f, 99};
    /** How far in a pixel of a window's own picture is from the edge before it counts as the open middle. */
    private static final int MIDDLE = 5;
    private static final int S = 16;

    public enum Kind { PLAIN, FROST, FOG, ICE }

    /**
     * A texture as the editor shows it: drawn as namespace:folder + name.png, the group and setting it belongs with
     * (the setting's preview shows it), and how many files it makes.
     */
    public record Item(String namespace, String folder, String name, Kind kind, String group, String setting, int variant) {
        public String path() {
            return folder + name + ".png";
        }

        /** Every file this picture makes, by its path: itself, or the frames and stages worked out from it. */
        public List<String> outputs() {
            List<String> out = new ArrayList<>();
            switch (kind) {
                case PLAIN -> out.add(path());
                case FROST -> {
                    for (int mask = 0; mask < 16; mask++) {
                        for (int stage = 0; stage < 4; stage++) {
                            out.add(folder + "frost_" + variant + "_" + mask + "_" + stage + ".png");
                        }
                    }
                }
                case FOG -> {
                    for (int mask = 0; mask < 16; mask++) {
                        out.add(folder + "condensation_" + variant + "_" + mask + ".png");
                    }
                }
                case ICE -> {
                    for (int stage = 0; stage < 4; stage++) {
                        out.add(folder + "ice_sheet_" + stage + ".png");
                    }
                }
            }
            return out;
        }

        /** The file at path worked out from the picture (see the class comment). */
        public Img output(String path, Img src) {
            String[] parts = path.substring(folder.length(), path.length() - 4).split("_");
            return switch (kind) {
                case PLAIN -> src.copy();
                case FROST -> frost(src, Integer.parseInt(parts[2]), Integer.parseInt(parts[3]));
                case FOG -> fog(src, Integer.parseInt(parts[2]));
                case ICE -> ice(src, Integer.parseInt(parts[2]));
            };
        }
    }

    /** Groups in the order the editor lists them, by the start of a texture's name, with the setting each shows in. */
    private static final String[][] GROUPS = {
            {"condensation", "windows", "condensation"}, {"frost", "windows", "frost"}, {"ice_sheet", "windows", "ice"},
            {"sand_sheet", "windows", "sand"}, {"crack", "marks", "cracks"}, {"arrow_hole", "marks", "arrow_holes"},
            {"print", "marks", "footprints"}, {"snow", "marks", "snowballs"}, {"shield_scratch", "marks", "shield_scratches"},
            {"ash_sheet", "marks", "ash"}, {"lightning", "marks", "lightning"}, {"tumbleweed", "world", "tumbleweeds"}};

    /** The start of an addon's group: its title follows. */
    public static final String ADDON = "addon:";

    private static List<Item> items;

    private Textures() {
    }

    /** Every texture the editor shows, in the order it lists them; read from the game's resources once. */
    public static List<Item> items() {
        if (items == null) {
            List<Item> found = new ArrayList<>();
            for (String name : names(com.w1z4r_d.residuum.ResiduumClient.MOD_ID, OVERLAY)) {
                Item item = item(name);
                if (item != null) {
                    found.add(item);
                }
            }
            found.sort(Comparator.comparingInt((Item i) -> groupIndex(i.name())).thenComparing(Item::name, Textures::natural));
            for (ResiduumApi.TextureSet set : ResiduumApi.textures()) {
                for (String name : names(set.namespace(), set.folder())) {
                    found.add(new Item(set.namespace(), set.folder(), name, Kind.PLAIN, ADDON + set.title(), "", 0));
                }
            }
            items = found;
        }
        return items;
    }

    /** The names of the PNGs right in folder of namespace (not in folders under it), sorted. */
    private static List<String> names(String namespace, String folder) {
        Map<String, Boolean> names = new TreeMap<>(Textures::natural);
        String dir = folder.substring(0, folder.length() - 1);
        for (var id : Minecraft.getInstance().getResourceManager().listResources(dir, id -> id.getPath().endsWith(".png")).keySet()) {
            String rest = id.getPath().substring(folder.length());
            if (id.getNamespace().equals(namespace) && !rest.contains("/")) {
                names.put(rest.substring(0, rest.length() - 4), true);
            }
        }
        return new ArrayList<>(names.keySet());
    }

    private static Item item(String name) {
        String[] parts = name.split("_");
        String group = "marks", setting = "";
        for (String[] g : GROUPS) {
            if (name.startsWith(g[0])) {
                group = g[1];
                setting = g[2];
                break;
            }
        }
        String ns = com.w1z4r_d.residuum.ResiduumClient.MOD_ID;
        if (name.equals("white")) {
            return null; // a plain white pixel to tint, nothing to draw on
        }
        if (name.startsWith("frost_")) {
            return parts[2].equals("15") && parts[3].equals("3")
                    ? new Item(ns, OVERLAY, name, Kind.FROST, group, setting, Integer.parseInt(parts[1])) : null;
        }
        if (name.startsWith("condensation_")) {
            return parts[2].equals("15") ? new Item(ns, OVERLAY, name, Kind.FOG, group, setting, Integer.parseInt(parts[1])) : null;
        }
        if (name.startsWith("ice_sheet_")) {
            return parts[2].equals("3") ? new Item(ns, OVERLAY, name, Kind.ICE, group, setting, 0) : null;
        }
        return new Item(ns, OVERLAY, name, Kind.PLAIN, group, setting, 0);
    }

    private static int groupIndex(String name) {
        for (int i = 0; i < GROUPS.length; i++) {
            if (name.startsWith(GROUPS[i][0])) {
                return i;
            }
        }
        return GROUPS.length;
    }

    /** Names with their numbers in order: print_2 before print_10. */
    static int natural(String a, String b) {
        String[] x = a.split("(?<=\\D)(?=\\d)|(?<=\\d)(?=\\D)"), y = b.split("(?<=\\D)(?=\\d)|(?<=\\d)(?=\\D)");
        for (int i = 0; i < Math.min(x.length, y.length); i++) {
            int c = Character.isDigit(x[i].charAt(0)) && Character.isDigit(y[i].charAt(0))
                    ? Long.compare(Long.parseLong(x[i]), Long.parseLong(y[i])) : x[i].compareTo(y[i]);
            if (c != 0) {
                return c;
            }
        }
        return Integer.compare(x.length, y.length);
    }

    /**
     * The picture at namespace:path as the packs below the custom one have it (the mod's own, or another resource
     * pack's), and as it is with the custom one; null where there is none.
     */
    public static Map<String, Img> layers(String namespace, String path) {
        Map<String, Img> out = new LinkedHashMap<>();
        for (var e : Minecraft.getInstance().getResourceManager().listResourceStacks(path.substring(0, path.lastIndexOf('/')),
                id -> id.getPath().equals(path)).entrySet()) {
            if (!e.getKey().getNamespace().equals(namespace)) {
                continue;
            }
            for (Resource r : e.getValue()) {
                try (InputStream in = r.open()) {
                    out.put(CustomPack.ID.equals(r.sourcePackId()) ? "custom" : "base", Img.read(in));
                } catch (IOException ex) {
                    com.w1z4r_d.residuum.ResiduumClient.LOGGER.warn("Could not read {}:{}", namespace, path, ex);
                }
            }
        }
        return out;
    }

    // --- Working out frames and stages from one picture ---

    /** Distances from pixel (x, y) to the left, right, bottom and top sides, in the frame mask's bit order. */
    private static int[] sides(int x, int y) {
        return new int[] {x, S - 1 - x, S - 1 - y, y};
    }

    private static int nearest(int[] d) {
        int k = 0;
        for (int i = 1; i < 4; i++) {
            if (d[i] < d[k]) {
                k = i;
            }
        }
        return k;
    }

    /**
     * Frost of a window framed on the sides in mask, at a stage: the crystals of the full picture that belong to a
     * framed side (that side is the nearest), or to the open middle, grown as far in as the stage reaches.
     */
    static Img frost(Img src, int mask, int stage) {
        Img out = new Img(S, S);
        for (int y = 0; y < S && y < src.h; y++) {
            for (int x = 0; x < S && x < src.w; x++) {
                int c = src.get(x, y);
                int[] d = sides(x, y);
                int near = nearest(d);
                if (c >>> 24 == 0) {
                    continue;
                }
                float depth;
                if (d[near] > MIDDLE) {
                    depth = d[near];
                } else if ((mask >> near & 1) != 0) {
                    depth = 99;
                    for (int i = 0; i < 4; i++) {
                        if ((mask >> i & 1) != 0) {
                            depth = Math.min(depth, d[i]);
                        }
                    }
                } else {
                    continue; // by a side the window runs on past: no frame for frost to start from
                }
                if (depth < REACH[stage]) {
                    out.set(x, y, c);
                }
            }
        }
        return out;
    }

    /**
     * Condensation of a window framed on the sides in mask: the full picture by its framed sides and in the middle;
     * by a side it runs on past, the thinner mist from further in, so nothing thickens there.
     */
    static Img fog(Img src, int mask) {
        Img out = new Img(S, S);
        int[][] in = {{6, 0}, {-6, 0}, {0, -6}, {0, 6}};
        for (int y = 0; y < S && y < src.h; y++) {
            for (int x = 0; x < S && x < src.w; x++) {
                int[] d = sides(x, y);
                int near = nearest(d);
                boolean keep = d[near] > MIDDLE || (mask >> near & 1) != 0;
                int sx = keep ? x : x + in[near][0], sy = keep ? y : y + in[near][1];
                out.set(x, y, src.in(sx, sy) ? src.get(sx, sy) : src.get(x, y));
            }
        }
        return out;
    }

    /** Outside ice at a stage: the full sheet coming in by patches, a quarter more of it each stage. */
    static Img ice(Img src, int stage) {
        Img out = src.copy();
        if (stage >= 3) {
            return out;
        }
        for (int y = 0; y < src.h; y++) {
            for (int x = 0; x < src.w; x++) {
                if (reveal(x, y, src.w) >= (stage + 1) / 4f) {
                    out.set(x, y, 0);
                }
            }
        }
        return out;
    }

    /** 0..1 in soft patches about 16 pixels across, wrapping round a sheet `size` wide so it still tiles. */
    private static float reveal(int x, int y, int size) {
        int cells = Math.max(1, size / 16);
        float gx = x * cells / (float) size, gy = y * cells / (float) size;
        int ix = (int) gx, iy = (int) gy;
        float fx = smooth(gx - ix), fy = smooth(gy - iy);
        float a = lattice(ix % cells, iy % cells), b = lattice((ix + 1) % cells, iy % cells);
        float c = lattice(ix % cells, (iy + 1) % cells), d = lattice((ix + 1) % cells, (iy + 1) % cells);
        float v = (a + (b - a) * fx) * (1 - fy) + (c + (d - c) * fx) * fy;
        return Math.clamp(0.8f * v + 0.2f * lattice(x * 31 + 7, y * 17 + 3), 0, 0.999f);
    }

    private static float smooth(float t) {
        return t * t * (3 - 2 * t);
    }

    private static float lattice(int x, int y) {
        int h = x * 0x27D4EB2D ^ y * 0x165667B1;
        h ^= h >>> 15;
        h *= 0x2C1B3C6D;
        h ^= h >>> 12;
        return (h & 0xFFFF) / 65536f;
    }

    /** Dev self-check of the working-out (see Settings.checkCode for the pattern). */
    public static void check() {
        Img full = new Img(S, S);
        java.util.Arrays.fill(full.px, 0xFFFFFFFF);
        Img f = frost(full, 0b0001, 0);
        check(f.get(0, 8) != 0 && f.get(15, 8) == 0 && f.get(8, 8) == 0, "frost grows only from a framed side");
        check(frost(full, 0b1111, 3).get(8, 8) != 0, "full frost reaches the middle");
        Img fog = new Img(S, S);
        for (int x = 0; x < S; x++) {
            for (int y = 0; y < S; y++) {
                fog.set(x, y, x < 3 ? 0xFFFF0000 : 0xFF0000FF);
            }
        }
        check(fog(fog, 0).get(0, 8) == 0xFF0000FF && fog(fog, 1).get(0, 8) == 0xFFFF0000, "fog thickens only by the frame");
        int shown = 0;
        for (int stage = 0; stage < 4; stage++) {
            int now = 0;
            for (int p : ice(full.fit(128, 128), stage).px) {
                now += p != 0 ? 1 : 0;
            }
            check(now >= shown, "each ice stage holds the last");
            shown = now;
        }
        check(shown == 128 * 128, "the last ice stage is all of it");
        check(natural("print_2", "print_10") < 0, "numbers in order");
    }

    private static void check(boolean ok, String what) {
        if (!ok) {
            throw new IllegalStateException("Textures check failed: " + what);
        }
    }
}
