package com.w1z4r_d.residuum.assets;

import com.w1z4r_d.residuum.Platform;
import com.w1z4r_d.residuum.ResiduumClient;
import com.w1z4r_d.residuum.ResiduumConfig;
import com.w1z4r_d.residuum.Settings;
import com.w1z4r_d.residuum.api.ResiduumApi;
import net.minecraft.SharedConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.repository.PackRepository;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;

/**
 * The player's own textures, as a resource pack the mod keeps in the resource packs folder: next to minecraft in it,
 * residuum holds the mod's textures, addons' their own folders, and residuum/settings.json the settings (as copied to
 * share them). "Custom assets" switches that pack on and off. Presets are such packs too, kept in the config folder;
 * exporting writes one to the resource packs folder, and any of them can be imported back, all or in part.
 */
public final class CustomPack {
    public static final String NAME = "Residuum (custom)", ID = "file/" + NAME;
    public static final String SETTINGS = "assets/residuum/settings.json";
    /** Limits on a pack from anyone: files read from it, and the size of any one of them. */
    private static final int MAX_ENTRIES = 4096, MAX_FILE = 2 << 20;

    private CustomPack() {
    }

    public static Path dir() {
        return Minecraft.getInstance().getResourcePackDirectory().resolve(NAME);
    }

    public static Path presetsDir() {
        return Platform.configDir().resolve("residuum").resolve("presets");
    }

    /** Where namespace:path lies in a pack, from its root. */
    public static String entry(String namespace, String path) {
        return "assets/" + namespace + "/" + path;
    }

    public static boolean enabled() {
        return Minecraft.getInstance().getResourcePackRepository().getSelectedIds().contains(ID);
    }

    /** Switches the pack on (on top of the others) or off, and reloads the game's resources. */
    public static void setEnabled(boolean on) {
        Minecraft mc = Minecraft.getInstance();
        PackRepository repo = mc.getResourcePackRepository();
        try {
            ensure();
        } catch (IOException e) {
            ResiduumClient.LOGGER.warn("Could not make the custom pack", e);
            return;
        }
        repo.reload();
        if (on) {
            repo.addPack(ID);
        } else {
            repo.removePack(ID);
        }
        mc.options.updateResourcePacks(repo);
    }

    /** After its files changed: switches it on, or reloads the resources if it already is. */
    public static void refresh() {
        if (enabled()) {
            Minecraft.getInstance().reloadResourcePacks();
        } else {
            setEnabled(true);
        }
    }

    /** Makes the pack's folder with its pack.mcmeta, if there is none. */
    private static void ensure() throws IOException {
        Path meta = dir().resolve("pack.mcmeta");
        if (!Files.exists(meta)) {
            Files.createDirectories(dir());
            Files.writeString(meta, mcmeta("Residuum: your own textures"));
        }
    }

    private static String mcmeta(String description) {
        int format = SharedConstants.getCurrentVersion().packVersion(PackType.CLIENT_RESOURCES).major();
        return "{\"pack\": {\"description\": \"" + description.replace("\"", "'") + "\", \"pack_format\": " + format
                + ", \"min_format\": " + format + ", \"max_format\": 1000}}\n";
    }

    /** The custom pack's own copy of namespace:path, or null. */
    public static Img read(String namespace, String path) {
        Path file = dir().resolve(entry(namespace, path));
        try {
            return Files.exists(file) ? Img.read(file) : null;
        } catch (IOException e) {
            ResiduumClient.LOGGER.warn("Could not read {}", file, e);
            return null;
        }
    }

    public static void write(String namespace, String path, Img img) throws IOException {
        ensure();
        img.write(dir().resolve(entry(namespace, path)));
    }

    public static void delete(String namespace, String path) throws IOException {
        Files.deleteIfExists(dir().resolve(entry(namespace, path)));
    }

    // --- Presets and exported packs ---

    /** A name safe as a file name: letters, digits, spaces, dashes and underscores, at most 48 of them. */
    public static String safeName(String name) {
        String s = name.strip().replaceAll("[^\\p{L}\\p{N} _-]", "_");
        return s.substring(0, Math.min(48, s.length())).strip();
    }

    public static List<String> presets() {
        List<String> names = new ArrayList<>();
        try (Stream<Path> files = Files.list(presetsDir())) {
            files.map(p -> p.getFileName().toString()).filter(n -> n.endsWith(".zip"))
                    .map(n -> n.substring(0, n.length() - 4)).sorted(Textures::natural).forEach(names::add);
        } catch (IOException e) {
            // no presets yet
        }
        return names;
    }

    public static Path preset(String name) {
        return presetsDir().resolve(safeName(name) + ".zip");
    }

    /** Saves the custom textures and the settings as a preset, or as a pack in the resource packs folder. */
    public static Path savePreset(String name, ResiduumConfig config) throws IOException {
        return zip(preset(name), name, config);
    }

    public static Path export(String name, ResiduumConfig config) throws IOException {
        return zip(Minecraft.getInstance().getResourcePackDirectory().resolve(safeName(name) + ".zip"), name, config);
    }

    private static Path zip(Path to, String name, ResiduumConfig config) throws IOException {
        if (safeName(name).isEmpty()) {
            throw new IOException("no name");
        }
        Files.createDirectories(to.getParent());
        Path tmp = to.resolveSibling(to.getFileName() + ".tmp");
        try (ZipOutputStream zip = new ZipOutputStream(Files.newOutputStream(tmp))) {
            put(zip, "pack.mcmeta", mcmeta("Residuum: " + safeName(name)).getBytes(StandardCharsets.UTF_8));
            put(zip, SETTINGS, Settings.code(config).getBytes(StandardCharsets.UTF_8));
            Path assets = dir().resolve("assets");
            if (Files.isDirectory(assets)) {
                try (Stream<Path> files = Files.walk(assets)) {
                    for (Path f : files.filter(f -> f.toString().endsWith(".png")).toList()) {
                        put(zip, dir().relativize(f).toString().replace('\\', '/'), Files.readAllBytes(f));
                    }
                }
            }
        }
        // Written aside first, so a failed save never leaves half a preset in place of a whole one
        Files.move(tmp, to, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        return to;
    }

    private static void put(ZipOutputStream zip, String name, byte[] data) throws IOException {
        zip.putNextEntry(new ZipEntry(name));
        zip.write(data);
        zip.closeEntry();
    }

    /** Packs in the resource packs folder with something of the mod's in them, but for the custom one. */
    public static List<Path> packs() {
        List<Path> out = new ArrayList<>();
        try (Stream<Path> files = Files.list(Minecraft.getInstance().getResourcePackDirectory())) {
            for (Path p : files.sorted().toList()) {
                if (!p.getFileName().toString().equals(NAME) && (Files.isDirectory(p) || p.toString().endsWith(".zip"))) {
                    if (holdsAssets(p)) {
                        out.add(p);
                    }
                }
            }
        } catch (IOException e) {
            // no folder
        }
        return out;
    }

    /** Whether a pack has something of the mod's in it, by the names of its files alone: nothing is unpacked. */
    private static boolean holdsAssets(Path pack) {
        List<String> spaces = new ArrayList<>(List.of(ResiduumClient.MOD_ID));
        ResiduumApi.textures().forEach(t -> spaces.add(t.namespace()));
        java.util.function.Predicate<String> ours = n -> spaces.stream().anyMatch(s -> n.startsWith("assets/" + s + "/"));
        try {
            if (Files.isDirectory(pack)) {
                return spaces.stream().anyMatch(s -> Files.isDirectory(pack.resolve("assets/" + s)));
            }
            try (ZipFile zip = new ZipFile(pack.toFile())) {
                return zip.stream().map(ZipEntry::getName).anyMatch(ours);
            }
        } catch (IOException e) {
            return false; // not a pack we can read
        }
    }

    // --- Reading a pack to import ---

    /** What a pack holds of the mod's: its textures by namespace:path, addons' apart, and its settings text. */
    public record Contents(String name, Map<String, Img> textures, Map<String, Img> addons, String settings) {
        public boolean isEmpty() {
            return textures.isEmpty() && addons.isEmpty() && settings == null;
        }
    }

    /**
     * Reads a pack (a zip or a folder) from anyone. Only what the mod knows is taken: PNGs of its own textures and of
     * addons', each a picture of reasonable size, and the settings file, which is checked again when applied.
     */
    public static Contents open(Path pack) throws IOException {
        Set<String> known = new HashSet<>();
        for (Textures.Item item : Textures.items()) {
            for (String out : item.outputs()) {
                known.add(entry(item.namespace(), out));
                if (!item.namespace().equals(ResiduumClient.MOD_ID)) {
                    // The same texture for packs of other sizes, in folders named by them
                    String rest = out.substring(item.folder().length());
                    for (String size : new String[] {"16/", "32/", "64/", "128/"}) {
                        known.add(entry(item.namespace(), item.folder() + size + rest));
                    }
                }
            }
        }
        Map<String, Img> textures = new LinkedHashMap<>(), addons = new LinkedHashMap<>();
        String[] settings = {null};
        Reader reader = (name, in) -> {
            if (name.equals(SETTINGS)) {
                settings[0] = new String(limited(in), StandardCharsets.UTF_8);
            } else if (known.contains(name)) {
                Img img = Img.read(new java.io.ByteArrayInputStream(limited(in)));
                String[] parts = name.split("/", 3);
                (parts[1].equals(ResiduumClient.MOD_ID) ? textures : addons).put(parts[1] + ":" + parts[2], img);
            }
        };
        String title = pack.getFileName().toString().replaceFirst("\\.zip$", "");
        if (Files.isDirectory(pack)) {
            try (Stream<Path> files = Files.walk(pack)) {
                int n = 0;
                for (Path f : files.filter(Files::isRegularFile).toList()) {
                    if (++n > MAX_ENTRIES) {
                        break;
                    }
                    try (InputStream in = Files.newInputStream(f)) {
                        reader.read(pack.relativize(f).toString().replace('\\', '/'), in);
                    }
                }
            }
        } else {
            try (ZipFile zip = new ZipFile(pack.toFile())) {
                int n = 0;
                for (ZipEntry e : java.util.Collections.list(zip.entries())) {
                    if (++n > MAX_ENTRIES) {
                        break;
                    }
                    if (!e.isDirectory()) {
                        try (InputStream in = zip.getInputStream(e)) {
                            reader.read(e.getName(), in);
                        }
                    }
                }
            }
        }
        return new Contents(title, textures, addons, settings[0]);
    }

    private interface Reader {
        void read(String name, InputStream in) throws IOException;
    }

    /** All of a file, refused past MAX_FILE so a small zip cannot unpack into something huge. */
    private static byte[] limited(InputStream in) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        for (int n; (n = in.read(buf)) > 0; ) {
            if (out.size() + n > MAX_FILE) {
                throw new IOException("a file in the pack is too big");
            }
            out.write(buf, 0, n);
        }
        return out.toByteArray();
    }

    /**
     * Takes into the custom pack what was picked of a pack: its textures, Winter Coat's, its settings. Returns how many
     * settings it set (see Settings.paste), -1 for none.
     */
    public static int apply(Contents pack, boolean textures, boolean addons, boolean settings, ResiduumConfig config)
            throws IOException {
        List<Map.Entry<String, Img>> files = new ArrayList<>();
        if (textures) {
            files.addAll(pack.textures().entrySet());
        }
        if (addons) {
            files.addAll(pack.addons().entrySet());
        }
        for (Map.Entry<String, Img> f : files) {
            String[] id = f.getKey().split(":", 2);
            write(id[0], id[1], f.getValue());
        }
        int set = settings && pack.settings() != null ? Settings.paste(pack.settings(), config) : -1;
        if (set >= 0) {
            config.save();
        }
        if (!files.isEmpty()) {
            refresh();
        }
        return set;
    }

    /** For the import screen: a pack's settings as a config, or null if it has none that read. */
    public static ResiduumConfig settingsOf(Contents pack) {
        ResiduumConfig c = new ResiduumConfig();
        return pack.settings() != null && Settings.paste(pack.settings(), c) >= 0 ? c : null;
    }
}
