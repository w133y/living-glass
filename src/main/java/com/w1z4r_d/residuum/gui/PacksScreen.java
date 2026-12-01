package com.w1z4r_d.residuum.gui;

import com.w1z4r_d.residuum.ResiduumClient;
import com.w1z4r_d.residuum.ResiduumConfig;
import com.w1z4r_d.residuum.Settings;
import com.w1z4r_d.residuum.assets.CustomPack;
import com.w1z4r_d.residuum.assets.Img;
import com.w1z4r_d.residuum.compat.Compat;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static com.w1z4r_d.residuum.gui.Widgets.*;

/**
 * Presets and packs: save the custom textures with the settings as a preset or export them as a resource pack; the
 * presets kept, each to import or delete; the packs in the resource packs folder that hold something of the mod's; a
 * pack from anywhere. Importing shows what a pack holds, its textures as pictures and the settings it would change,
 * and takes only the parts ticked.
 */
public class PacksScreen extends Screen {
    private static final int PAD = 6, HEAD = 26, ROW = 20, SHOWN = 48;
    private static final long CONFIRM_NANOS = 3_000_000_000L;

    private final TextureEditorScreen editor;
    private String name = "";
    private String status = "";
    private int scroll;
    private String armed;
    private long armedAt;
    /** The pack being imported, and which of its parts are ticked: textures, Winter Coat's, settings. */
    private CustomPack.Contents pack;
    private final boolean[] take = {true, true, true};
    private final List<String> thumbs = new ArrayList<>();
    /** Read from disk when the screen opens and after anything changes them, not every frame. */
    private List<String> presets = List.of(), changes = List.of();
    private List<Path> packs = List.of();
    private EditBox nameBox;
    private int x0, w;

    public PacksScreen(TextureEditorScreen editor) {
        super(Component.translatable("residuum.packs.title"));
        this.editor = editor;
        reload();
    }

    private void reload() {
        presets = CustomPack.presets();
        packs = CustomPack.packs();
    }

    /** Opens straight onto importing a pack dropped on the editor. */
    public PacksScreen(TextureEditorScreen editor, Path dropped) {
        this(editor);
        open(dropped);
    }

    @Override
    protected void init() {
        w = Math.min(380, this.width - 2 * PAD);
        x0 = (this.width - w) / 2;
        this.addRenderableWidget(Compat.canvas(0, 0, this.width, this.height, this::paint));
        this.addRenderableWidget(new TextButton(this.width - PAD - 60, 5, 60, 16, Component.translatable("gui.back"), this::onClose));
        if (pack != null) {
            importRows();
        } else {
            listRows();
        }
    }

    private void rebuild() {
        this.clearWidgets();
        this.init();
    }

    private int y(int row) {
        return HEAD + 8 + row * 22 - scroll;
    }

    private TextButton button(int x, int y, int bw, String key, Runnable action, Object... args) {
        TextButton b = new TextButton(x, y, bw, 16, Component.translatable(key, args), action);
        if (y >= HEAD + 2 && y + 16 <= this.height - PAD) {
            this.addRenderableWidget(b);
        }
        return b;
    }

    /** Saving, the presets, the packs found, and a pack from anywhere. */
    private void listRows() {
        int row = 0;
        nameBox = new EditBox(this.font, x0, y(row) + 12, w - 168, 16, Component.translatable("residuum.packs.name"));
        nameBox.setHint(Component.translatable("residuum.packs.name").withColor(DIM));
        nameBox.setMaxLength(48);
        nameBox.setValue(name);
        nameBox.setResponder(n -> name = n);
        if (y(row) + 12 >= HEAD + 2) {
            this.addRenderableWidget(nameBox);
        }
        button(x0 + w - 164, y(row) + 12, 80, "residuum.packs.save", this::savePreset).accent = true;
        button(x0 + w - 80, y(row) + 12, 80, "residuum.packs.export", this::export);
        row += 2;
        for (String preset : presets) {
            row++;
            int y = y(row) + 4;
            String id = "preset:" + preset;
            button(x0 + w - 164, y, 80, "residuum.packs.open", () -> open(CustomPack.preset(preset)));
            button(x0 + w - 80, y, 80, id.equals(armed) && System.nanoTime() - armedAt < CONFIRM_NANOS
                    ? "residuum.packs.delete_confirm" : "residuum.packs.delete", () -> delete(preset));
        }
        row += 2;
        for (Path p : packs) {
            row++;
            button(x0 + w - 80, y(row) + 4, 80, "residuum.packs.open", () -> open(p));
        }
    }

    private void importRows() {
        int y = HEAD + 30;
        String[] keys = {"residuum.packs.take_textures", "residuum.packs.take_addons", "residuum.packs.take_settings"};
        int[] counts = {pack.textures().size(), pack.addons().size(), changes.size()};
        for (int i = 0; i < 3; i++) {
            if (counts[i] == 0) {
                continue;
            }
            int k = i;
            button(x0, y, w, keys[i], () -> {
                take[k] = !take[k];
                rebuild();
            }, (take[i] ? "☑ " : "☐ "), counts[i]);
            y += 20;
        }
        button(x0 + w - 164, this.height - PAD - 18, 80, "residuum.packs.cancel", () -> {
            pack = null;
            release();
            rebuild();
        });
        button(x0 + w - 80, this.height - PAD - 18, 80, "residuum.packs.import", this::apply).accent = true;
    }

    private void paint(Painter p) {
        p.fill(0, 0, this.width, this.height, SHADE);
        p.fill(0, 0, this.width, HEAD, PANEL);
        p.fill(0, HEAD, this.width, HEAD + 1, LINE);
        p.blit("residuum", "icon.png", PAD, 5, 16, 16, 0, 0, 1, 1, 1, 1, 0xFFFFFFFF);
        Component title = pack == null ? getTitle() : Component.translatable("residuum.packs.importing", pack.name());
        p.text(Component.literal(fit(title.getString(), this.width - 100)), PAD + 22, 9, TEXT, false);
        p.text(Component.literal(fit(status, w)), x0, this.height - PAD - 30, ACCENT, false);
        p.scissor(0, HEAD + 2, this.width, this.height - PAD);
        if (pack == null) {
            paintList(p);
        } else {
            paintImport(p);
        }
        p.endScissor();
    }

    private void paintList(Painter p) {
        int row = 0;
        p.text(Component.literal(fit(Component.translatable("residuum.packs.save_title").getString(), w)), x0, y(row), SUB, false);
        row += 2;
        p.text(Component.translatable("residuum.packs.presets"), x0, y(row) + 6, SUB, false);
        if (presets.isEmpty()) {
            p.text(Component.translatable("residuum.packs.no_presets"), x0, y(row + 1) + 8, DIM, false);
        }
        for (String preset : presets) {
            row++;
            box(p, x0 - 2, y(row) + 2, x0 + w + 2, y(row) + 22, CARD);
            p.text(Component.literal(fit(preset, w - 172)), x0 + 4, y(row) + 8, TEXT, false);
        }
        row += 2;
        p.text(Component.translatable("residuum.packs.found"), x0, y(row) + 6, SUB, false);
        if (packs.isEmpty()) {
            p.text(Component.translatable("residuum.packs.none_found"), x0, y(row + 1) + 8, DIM, false);
        }
        for (Path pack : packs) {
            row++;
            box(p, x0 - 2, y(row) + 2, x0 + w + 2, y(row) + 22, CARD);
            p.text(Component.literal(fit(pack.getFileName().toString(), w - 90)), x0 + 4, y(row) + 8, TEXT, false);
        }
        row += 2;
        for (String line : wrap(Component.translatable("residuum.packs.drop_hint").getString(), w)) {
            p.text(Component.literal(line), x0, y(row) + 8, DIM, false);
            row++;
        }
    }

    /** What the pack holds: its textures as pictures, then the settings it would change, from what to what. */
    private void paintImport(Painter p) {
        int y = HEAD + 10;
        p.text(Component.translatable("residuum.packs.pick"), x0, y, SUB, false);
        int rows = 0;
        for (int i = 0; i < 3; i++) {
            rows += i == 0 && !pack.textures().isEmpty() || i == 1 && !pack.addons().isEmpty()
                    || i == 2 && !changes.isEmpty() ? 1 : 0;
        }
        y = HEAD + 30 + rows * 20 + 4;
        int x = x0;
        for (String id : thumbs) {
            if (x + 18 > x0 + w) {
                x = x0;
                y += 20;
            }
            box(p, x, y, x + 18, y + 18, CARD);
            p.blit(ResiduumClient.MOD_ID, id, x + 1, y + 1, 16, 16, 0, 0, 1, 1, 1, 1, 0xFFFFFFFF);
            x += 20;
        }
        int more = pack.textures().size() + pack.addons().size() - thumbs.size();
        if (more > 0) {
            p.text(Component.translatable("residuum.packs.more", more), x + 2, y + 5, DIM, false);
        }
        y += thumbs.isEmpty() ? 0 : 26;
        for (String line : changes) {
            if (y + 10 > this.height - PAD - 34) {
                p.text(Component.literal("…"), x0, y, DIM, false);
                break;
            }
            p.text(Component.literal(fit(line, w)), x0, y, SUB, false);
            y += 10;
        }
    }

    /** The settings the pack would change, each as "name: now → the pack's". */
    private List<String> changes() {
        List<String> out = new ArrayList<>();
        ResiduumConfig theirs = CustomPack.settingsOf(pack), mine = ResiduumConfig.get();
        if (theirs == null) {
            return out;
        }
        for (Settings.Entry e : Settings.ALL) {
            if (!Settings.same(e, theirs, mine)) {
                out.add(Settings.name(e.key()).getString() + ": " + value(e, mine) + " → " + value(e, theirs));
            }
        }
        return out;
    }

    private static String value(Settings.Entry e, ResiduumConfig c) {
        return switch (e) {
            case Settings.Toggle t -> Component.translatable(t.get().apply(c) ? "options.on" : "options.off").getString();
            case Settings.Slider s -> s.format(s.get().applyAsDouble(c));
        };
    }

    // --- Actions ---

    private void savePreset() {
        try {
            CustomPack.savePreset(name, ResiduumConfig.get());
            status = Component.translatable("residuum.packs.saved", CustomPack.safeName(name)).getString();
        } catch (IOException e) {
            status = Component.translatable("residuum.packs.failed", e.getMessage()).getString();
        }
        reload();
        rebuild();
    }

    private void export() {
        try {
            Path to = CustomPack.export(name, ResiduumConfig.get());
            status = Component.translatable("residuum.packs.exported", to.getFileName().toString()).getString();
        } catch (IOException e) {
            status = Component.translatable("residuum.packs.failed", e.getMessage()).getString();
        }
        reload();
        rebuild();
    }

    private void delete(String preset) {
        String id = "preset:" + preset;
        if (!id.equals(armed) || System.nanoTime() - armedAt > CONFIRM_NANOS) {
            armed = id;
            armedAt = System.nanoTime();
        } else {
            try {
                Files.deleteIfExists(CustomPack.preset(preset));
                status = Component.translatable("residuum.packs.deleted", preset).getString();
            } catch (IOException e) {
                status = Component.translatable("residuum.packs.failed", e.getMessage()).getString();
            }
            armed = null;
        }
        reload();
        rebuild();
    }

    /** Reads a pack for importing and shows what it holds. */
    private void open(Path path) {
        try {
            CustomPack.Contents c = CustomPack.open(path);
            if (c.isEmpty()) {
                status = Component.translatable("residuum.packs.empty", path.getFileName().toString()).getString();
            } else {
                pack = c;
                changes = changes();
                take[0] = take[1] = take[2] = true;
                int i = 0;
                for (Map<String, Img> group : List.of(c.textures(), c.addons())) {
                    for (Img img : group.values()) {
                        if (i >= SHOWN) {
                            break;
                        }
                        String id = "import/" + i++ + ".png";
                        Compat.showTexture(ResiduumClient.MOD_ID, id, img.w, img.h, img.px);
                        thumbs.add(id);
                    }
                }
            }
        } catch (IOException e) {
            status = Component.translatable("residuum.packs.failed", e.getMessage()).getString();
        }
        if (this.minecraft != null) {
            rebuild();
        }
    }

    private void apply() {
        try {
            int set = CustomPack.apply(pack, take[0], take[1], take[2], ResiduumConfig.get());
            status = Component.translatable("residuum.packs.imported", pack.name(), Math.max(0, set)).getString();
            editor.forget();
        } catch (IOException e) {
            status = Component.translatable("residuum.packs.failed", e.getMessage()).getString();
        }
        pack = null;
        release();
        reload();
        rebuild();
    }

    private void release() {
        for (String id : thumbs) {
            Compat.releaseTexture(ResiduumClient.MOD_ID, id);
        }
        thumbs.clear();
    }

    @Override
    public boolean mouseScrolled(double x, double y, double scrollX, double scrollY) {
        if (pack == null && scrollY != 0) {
            scroll = Math.max(0, scroll - (int) (scrollY * 22));
            rebuild();
            return true;
        }
        return super.mouseScrolled(x, y, scrollX, scrollY);
    }

    @Override
    public void onFilesDrop(List<Path> paths) {
        if (!paths.isEmpty()) {
            release();
            open(paths.getFirst());
        }
    }

    @Override
    public void onClose() {
        if (pack != null) {
            pack = null;
            release();
            rebuild();
            return;
        }
        Compat.setScreen(this.minecraft, editor);
    }
}
