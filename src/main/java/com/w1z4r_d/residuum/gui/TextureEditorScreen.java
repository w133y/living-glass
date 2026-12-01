package com.w1z4r_d.residuum.gui;

import com.w1z4r_d.residuum.ResiduumClient;
import com.w1z4r_d.residuum.assets.CustomPack;
import com.w1z4r_d.residuum.assets.Img;
import com.w1z4r_d.residuum.assets.Textures;
import com.w1z4r_d.residuum.compat.Compat;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import static com.w1z4r_d.residuum.gui.Widgets.*;

/**
 * The texture editor: the mod's textures down the left, the one picked big in the middle to draw on, and on the right
 * the colour, the colours it already has, and the live preview of its effect. What is drawn shows at once in the world
 * and the preview; Save writes it into the custom resource pack (see CustomPack) and switches that on. Frost,
 * condensation and outside ice are drawn as one picture, the window framed all round and fully grown; the frames and
 * stages below the canvas show what is worked out from it, and any of them can be touched up by hand.
 * <p>
 * Keys: B pen, E eraser, F fill, I picker, [ and ] brush size, M mirror, Ctrl+Z undo, Ctrl+Y redo, Ctrl+S save,
 * Up and Down the texture. Right-click picks a colour, the wheel zooms, the middle button or Space drags the picture.
 * A PNG dropped on the window goes onto the texture; a pack dropped on it opens for import.
 */
public class TextureEditorScreen extends Screen {
    private static final int PAD = 6, HEAD = 26, GAP = 6, ROW = 20, TOOL = 18, UNDO_STEPS = 100;
    private static final long CONFIRM_NANOS = 3_000_000_000L;
    private static final String CANVAS = "editor/canvas.png", SV = "editor/sv.png", HUE = "editor/hue.png",
            ALPHA = "editor/alpha.png", CHECKER = "editor/checker.png";
    /** The checker picture, in 8-pixel cells. */
    private static final int CHECKER_SIZE = 256;

    private enum Tool { PEN, ERASE, FILL, PICK }

    /** One texture as edited: its picture, the hand-touched frames worked out from it, and its undo history. */
    private static final class Edit {
        final Textures.Item item;
        final Img base;
        Img src;
        final Map<String, Img> frames = new HashMap<>();
        final ArrayDeque<Step> undo = new ArrayDeque<>(), redo = new ArrayDeque<>();
        boolean dirty;

        Edit(Textures.Item item) {
            this.item = item;
            Img base = Textures.layers(item.namespace(), item.path()).get("base");
            this.base = base != null ? base : new Img(16, 16);
            Img custom = CustomPack.read(item.namespace(), item.path());
            src = custom != null ? custom : this.base.copy();
            for (String out : item.outputs()) {
                Img saved = out.equals(item.path()) ? null : CustomPack.read(item.namespace(), out);
                if (saved != null && !saved.same(item.output(out, src))) {
                    frames.put(out, saved);
                }
            }
        }

        Img output(String path) {
            Img own = frames.get(path);
            return own != null ? own : item.output(path, src);
        }

        boolean isDefault() {
            return frames.isEmpty() && src.same(base);
        }
    }

    /** A picture before a change: the source (frame null) or a frame, null where the frame was not touched yet. */
    private record Step(String frame, Img before) {
    }

    /** Something clickable drawn this frame. */
    private record Hit(int x0, int y0, int x1, int y1, Runnable action, String tip) {
        boolean in(double x, double y) {
            return x >= x0 && x < x1 && y >= y0 && y < y1;
        }
    }

    private static int selected;
    private static int color = 0xFFFFFFFF;
    private static Tool tool = Tool.PEN;
    private static int brush = 1;
    private static boolean mirror;

    private final Screen parent;
    private final List<Textures.Item> items = Textures.items();
    private final Map<Textures.Item, Edit> edits = new HashMap<>();
    private final Preview preview = new Preview();
    private final List<Hit> hits = new ArrayList<>();
    private final Set<String> shown = new LinkedHashSet<>();
    private final List<Integer> recent = new ArrayList<>();
    /** Worked out once rather than every frame: the list's rows, each texture's name as it fits, the colours shown. */
    private List<Object> rows;
    private final Map<Textures.Item, String> labels = new HashMap<>();
    private List<Integer> colours;
    /** The frame being drawn on: its sides that are frame (bit 1 left, 2 right, 4 bottom, 8 top) and stage 0-3. */
    private int mask = 15, stage = 3;
    private int zoomSteps, panX, panY;
    private float hue, sat, bright = 1, listScroll;
    private int side, listTop, listBottom, cx, cy, cw, ch, rx, rw;
    private int mouseX, mouseY, lastPx = Integer.MIN_VALUE, lastPy;
    /** What a drag does: 0 nothing, 1 draws, 2 pans, 3 picks saturation and brightness, 4 hue, 5 opacity. */
    private int drag;
    private boolean space, canvasStale = true, settingHex;
    private long discardArmed, uploaded;
    private float shownHue = -1;
    private int shownColour = -1;
    private String status = "";
    private EditBox hex;
    private TextButton save, done, custom;

    public TextureEditorScreen(Screen parent) {
        super(Component.translatable("residuum.editor.title"));
        this.parent = parent;
        float[] hsv = hsv(color);
        hue = hsv[0];
        sat = hsv[1];
        bright = hsv[2];
    }

    /** Drops what was read from the custom pack, after an import changed it. */
    void forget() {
        edits.clear();
        canvasStale = true;
    }

    @Override
    protected void init() {
        selected = Math.clamp(selected, 0, Math.max(0, items.size() - 1));
        side = this.width < 480 ? 96 : 120;
        rw = 112;
        listTop = HEAD + 6;
        listBottom = this.height - PAD;
        rx = this.width - PAD - rw;
        cx = PAD + side + GAP + TOOL + 4;
        cy = listTop;
        cw = rx - GAP - cx;
        ch = listBottom - cy - (frames(item()) ? 32 : 14);

        int[] checker = new int[CHECKER_SIZE * CHECKER_SIZE];
        for (int j = 0; j < CHECKER_SIZE; j++) {
            for (int i = 0; i < CHECKER_SIZE; i++) {
                checker[j * CHECKER_SIZE + i] = (i / 8 + j / 8) % 2 == 0 ? 0xFF3A3F47 : 0xFF2A2E35;
            }
        }
        Compat.showTexture(ResiduumClient.MOD_ID, CHECKER, CHECKER_SIZE, CHECKER_SIZE, checker);
        int[] hues = new int[128];
        for (int j = 0; j < 128; j++) {
            hues[j] = 0xFF000000 | rgb(j / 128f, 1, 1);
        }
        Compat.showTexture(ResiduumClient.MOD_ID, HUE, 1, 128, hues);
        shownHue = -1;
        shownColour = -1;
        this.addRenderableWidget(Compat.canvas(0, 0, this.width, this.height, this::paint));
        done = new TextButton(this.width - PAD - 60, 5, 60, 16, Component.translatable("gui.done"), this::onClose);
        save = new TextButton(this.width - PAD - 124, 5, 60, 16, Component.translatable("residuum.editor.save"), this::save);
        save.accent = true;
        TextButton packs = new TextButton(this.width - PAD - 188, 5, 60, 16, Component.translatable("residuum.editor.packs"),
                () -> Compat.setScreen(this.minecraft, new PacksScreen(this)));
        custom = new TextButton(this.width - PAD - 188 - 4 - 120, 5, 120, 16, Component.empty(), this::toggleCustom);
        this.addRenderableWidget(custom);
        this.addRenderableWidget(packs);
        this.addRenderableWidget(save);
        this.addRenderableWidget(done);
        hex = new EditBox(this.font, rx + 20, listTop, rw - 20, 16, Component.translatable("residuum.editor.hex"));
        hex.setMaxLength(9);
        hex.setResponder(text -> {
            if (!settingHex) {
                Integer c = parseHex(text);
                if (c != null) {
                    pick(c, false);
                }
            }
        });
        showHex();
        this.addRenderableWidget(hex);
        select(selected);
    }

    private Textures.Item item() {
        return items.isEmpty() ? null : items.get(selected);
    }

    private Edit edit() {
        Textures.Item item = item();
        return item == null ? null : edits.computeIfAbsent(item, Edit::new);
    }

    private static boolean frames(Textures.Item item) {
        return item != null && item.kind() != Textures.Kind.PLAIN;
    }

    private static boolean live(Textures.Item item) {
        // An addon's may go into the block atlas, or be built into something else when resources load: after a save
        return item.namespace().equals(ResiduumClient.MOD_ID);
    }

    private void select(int index) {
        boolean wereFrames = frames(item());
        selected = Math.clamp(index, 0, Math.max(0, items.size() - 1));
        mask = 15;
        stage = 3;
        zoomSteps = panX = panY = 0;
        canvasStale = true;
        Textures.Item item = item();
        if (item != null && !item.setting().isEmpty()) {
            preview.show(item.setting());
        }
        if (wereFrames != frames(item) && this.minecraft != null) {
            this.clearWidgets();
            this.init();
        }
    }

    // --- The frame being drawn on ---

    /** The path of the frame shown, or null for the picture itself. */
    private String frame() {
        Textures.Item item = item();
        String f = switch (item.kind()) {
            case PLAIN -> null;
            case FROST -> item.folder() + "frost_" + item.variant() + "_" + mask + "_" + stage + ".png";
            case FOG -> item.folder() + "condensation_" + item.variant() + "_" + mask + ".png";
            case ICE -> item.folder() + "ice_sheet_" + stage + ".png";
        };
        return f == null || f.equals(item.path()) ? null : f;
    }

    private Img shownImage() {
        Edit e = edit();
        String f = frame();
        return f == null ? e.src : e.output(f);
    }

    /** The picture to draw on, keeping what it was for undo; a frame worked out so far becomes one of its own. */
    private Img begin() {
        Edit e = edit();
        String f = frame();
        Img before = f == null ? e.src : e.frames.get(f);
        e.undo.push(new Step(f, before == null ? null : before.copy()));
        if (e.undo.size() > UNDO_STEPS) {
            e.undo.removeLast();
        }
        e.redo.clear();
        e.dirty = true;
        if (f == null) {
            return e.src;
        }
        return e.frames.computeIfAbsent(f, p -> e.item.output(p, e.src));
    }

    private void undo(boolean back) {
        Edit e = edit();
        ArrayDeque<Step> from = back ? e.undo : e.redo, to = back ? e.redo : e.undo;
        if (from.isEmpty()) {
            return;
        }
        Step step = from.pop();
        Img now = step.frame() == null ? e.src : e.frames.get(step.frame());
        to.push(new Step(step.frame(), now == null ? null : now.copy()));
        if (step.frame() == null) {
            e.src = step.before();
        } else if (step.before() == null) {
            e.frames.remove(step.frame());
        } else {
            e.frames.put(step.frame(), step.before());
        }
        e.dirty = true;
        changed(true);
    }

    /** Shows the change on the canvas, and with all the frames it makes in the world and the preview once it is done. */
    private void changed(boolean done) {
        canvasStale = true;
        Edit e = edit();
        if (done && live(e.item)) {
            for (String out : e.item.outputs()) {
                Img img = e.output(out);
                Compat.showTexture(e.item.namespace(), out, img.w, img.h, img.px);
                shown.add(e.item.namespace() + ":" + out);
            }
        }
    }

    private void releaseShown() {
        for (String id : shown) {
            String[] parts = id.split(":", 2);
            Compat.releaseTexture(parts[0], parts[1]);
        }
        shown.clear();
        for (String id : List.of(CANVAS, SV, ALPHA)) {
            Compat.releaseTexture(ResiduumClient.MOD_ID, id);
        }
        shownHue = -1;
        shownColour = -1;
    }

    // --- Drawing ---

    private void paintAt(int px, int py) {
        Img img = shownImage();
        if (tool == Tool.PICK) {
            if (img.in(px, py)) {
                pick(img.get(px, py), true);
            }
            return;
        }
        int c = tool == Tool.ERASE ? 0 : color;
        if (tool == Tool.FILL) {
            fill(img, px, py, c);
            return;
        }
        if (lastPx == Integer.MIN_VALUE) {
            dab(img, px, py, c);
        } else {
            // A line from the last pixel, so a quick stroke leaves no gaps
            int x = lastPx, y = lastPy, dx = Math.abs(px - x), dy = -Math.abs(py - y);
            int sx = x < px ? 1 : -1, sy = y < py ? 1 : -1, err = dx + dy;
            while (true) {
                dab(img, x, y, c);
                if (x == px && y == py) {
                    break;
                }
                int e2 = 2 * err;
                if (e2 >= dy) {
                    err += dy;
                    x += sx;
                }
                if (e2 <= dx) {
                    err += dx;
                    y += sy;
                }
            }
        }
        lastPx = px;
        lastPy = py;
    }

    /** The brush at a pixel: a square of its size, and mirrored across the picture if mirroring is on. */
    private static void dab(Img img, int px, int py, int c) {
        for (int dy = 0; dy < brush; dy++) {
            for (int dx = 0; dx < brush; dx++) {
                int x = px + dx - (brush - 1) / 2, y = py + dy - (brush - 1) / 2;
                if (img.in(x, y)) {
                    img.set(x, y, c);
                }
                if (mirror && img.in(img.w - 1 - x, y)) {
                    img.set(img.w - 1 - x, y, c);
                }
            }
        }
    }

    /** Fills the patch of one colour round a pixel (touching by its sides) with c. */
    private static void fill(Img img, int px, int py, int c) {
        if (!img.in(px, py) || img.get(px, py) == c) {
            return;
        }
        int from = img.get(px, py);
        ArrayDeque<int[]> todo = new ArrayDeque<>();
        todo.push(new int[] {px, py});
        while (!todo.isEmpty()) {
            int[] p = todo.pop();
            if (img.in(p[0], p[1]) && img.get(p[0], p[1]) == from) {
                img.set(p[0], p[1], c);
                todo.push(new int[] {p[0] + 1, p[1]});
                todo.push(new int[] {p[0] - 1, p[1]});
                todo.push(new int[] {p[0], p[1] + 1});
                todo.push(new int[] {p[0], p[1] - 1});
            }
        }
    }

    // --- Colour ---

    private void pick(int argb, boolean fromPicture) {
        color = argb;
        float[] hsv = hsv(argb);
        if (hsv[1] > 0 && hsv[2] > 0) {
            hue = hsv[0];
        }
        if (hsv[2] > 0) {
            sat = hsv[1];
        }
        bright = hsv[2];
        if (fromPicture || !hex.isFocused()) {
            showHex();
        }
    }

    private void fromHsv(float alpha) {
        color = Math.round(alpha * 255) << 24 | rgb(hue, sat, bright);
        showHex();
    }

    private void showHex() {
        if (hex != null) {
            settingHex = true;
            hex.setValue(String.format(Locale.ROOT, "#%08X", color));
            settingHex = false;
        }
    }

    private void remember(int c) {
        recent.remove(Integer.valueOf(c));
        recent.addFirst(c);
        if (recent.size() > 10) {
            recent.removeLast();
        }
    }

    static Integer parseHex(String text) {
        String t = text.strip().replace("#", "");
        try {
            if (t.length() == 6) {
                return 0xFF000000 | Integer.parseUnsignedInt(t, 16);
            }
            if (t.length() == 8) {
                return (int) Long.parseLong(t, 16);
            }
        } catch (NumberFormatException e) {
            // not a colour yet, while it is typed
        }
        return null;
    }

    static float[] hsv(int argb) {
        float r = (argb >> 16 & 0xFF) / 255f, g = (argb >> 8 & 0xFF) / 255f, b = (argb & 0xFF) / 255f;
        float max = Math.max(r, Math.max(g, b)), min = Math.min(r, Math.min(g, b)), d = max - min;
        float h = d == 0 ? 0 : max == r ? ((g - b) / d + 6) % 6 : max == g ? (b - r) / d + 2 : (r - g) / d + 4;
        return new float[] {h / 6, max == 0 ? 0 : d / max, max};
    }

    static int rgb(float h, float s, float v) {
        float f = (h * 6) % 6, c = v * s, x = c * (1 - Math.abs(f % 2 - 1)), m = v - c;
        float r, g, b;
        switch ((int) f) {
            case 0 -> { r = c; g = x; b = 0; }
            case 1 -> { r = x; g = c; b = 0; }
            case 2 -> { r = 0; g = c; b = x; }
            case 3 -> { r = 0; g = x; b = c; }
            case 4 -> { r = x; g = 0; b = c; }
            default -> { r = c; g = 0; b = x; }
        }
        return Math.round((r + m) * 255) << 16 | Math.round((g + m) * 255) << 8 | Math.round((b + m) * 255);
    }

    // --- Saving, importing, switching the pack ---

    private boolean unsaved() {
        return edits.values().stream().anyMatch(e -> e.dirty);
    }

    private void save() {
        try {
            int files = 0;
            for (Edit e : edits.values()) {
                if (!e.dirty) {
                    continue;
                }
                boolean plain = e.isDefault();
                for (String out : e.item.outputs()) {
                    if (plain) {
                        CustomPack.delete(e.item.namespace(), out);
                    } else {
                        CustomPack.write(e.item.namespace(), out, e.output(out));
                    }
                    files++;
                }
                e.dirty = false;
            }
            releaseShown();
            canvasStale = true;
            if (files > 0) {
                CustomPack.refresh();
            }
            status = Component.translatable("residuum.editor.saved", files).getString();
        } catch (IOException ex) {
            ResiduumClient.LOGGER.warn("Could not save the textures", ex);
            status = Component.translatable("residuum.editor.save_failed", ex.getMessage()).getString();
        }
    }

    private void toggleCustom() {
        releaseShown();
        canvasStale = true;
        CustomPack.setEnabled(!CustomPack.enabled());
    }

    /** A PNG onto the frame shown, brought to its size. */
    private void importPng(Path path) {
        try {
            Img in = Img.read(path);
            Img target = begin();
            Img fitted = in.fit(target.w, target.h);
            System.arraycopy(fitted.px, 0, target.px, 0, target.px.length);
            changed(true);
            status = Component.translatable("residuum.editor.imported", path.getFileName().toString()).getString();
        } catch (IOException ex) {
            status = Component.translatable("residuum.editor.import_failed", ex.getMessage()).getString();
        }
    }

    private void reset() {
        Edit e = edit();
        begin();
        e.frames.clear();
        e.src = e.base.copy();
        changed(true);
    }

    @Override
    public void onFilesDrop(List<Path> paths) {
        if (paths.isEmpty()) {
            return;
        }
        Path p = paths.getFirst();
        String name = p.getFileName().toString().toLowerCase(Locale.ROOT);
        if (name.endsWith(".png")) {
            importPng(p);
        } else if (name.endsWith(".zip") || Files.isDirectory(p)) {
            Compat.setScreen(this.minecraft, new PacksScreen(this, p));
        }
    }

    @Override
    public void onClose() {
        if (unsaved() && System.nanoTime() - discardArmed > CONFIRM_NANOS) {
            discardArmed = System.nanoTime();
            return;
        }
        releaseShown();
        Compat.releaseTexture(ResiduumClient.MOD_ID, CHECKER);
        Compat.releaseTexture(ResiduumClient.MOD_ID, HUE);
        Compat.setScreen(this.minecraft, this.parent);
    }

    // --- Painting ---

    private void paint(Painter p) {
        hits.clear();
        Edit e = edit();
        p.fill(0, 0, this.width, this.height, SHADE);
        p.fill(0, 0, this.width, HEAD, PANEL);
        p.fill(0, HEAD, this.width, HEAD + 1, LINE);
        p.blit("residuum", "icon.png", PAD, 5, 16, 16, 0, 0, 1, 1, 1, 1, 0xFFFFFFFF);
        p.text(Component.literal(fit(getTitle().getString(), custom.getX() - PAD - 30)), PAD + 22, 9, TEXT, false);
        boolean on = CustomPack.enabled();
        custom.setMessage(Component.translatable(on ? "residuum.editor.custom_on" : "residuum.editor.custom_off"));
        custom.accent = on;
        boolean armed = System.nanoTime() - discardArmed < CONFIRM_NANOS;
        done.setMessage(Component.translatable(armed ? "residuum.editor.discard" : "gui.done"));
        done.accent = armed;
        save.active = unsaved();
        if (e == null) {
            p.text(Component.translatable("residuum.editor.none"), cx, cy, SUB, false);
            return;
        }
        paintList(p);
        paintTools(p);
        paintCanvas(p, e);
        paintColour(p, e);
    }

    private void paintList(Painter p) {
        int x = PAD, w = side;
        box(p, x - 3, listTop - 3, x + w + 3, listBottom + 3, PANEL);
        if (rows == null) {
            rows = rows();
        }
        int total = 0;
        for (Object r : rows) {
            total += r instanceof String ? 14 : ROW;
        }
        listScroll = Math.clamp(listScroll, 0, Math.max(0, total - (listBottom - listTop)));
        p.scissor(x, listTop, x + w, listBottom);
        int y = listTop - Math.round(listScroll);
        for (Object r : rows) {
            int rowH = r instanceof String ? 14 : ROW;
            if (y + rowH <= listTop || y >= listBottom) {
                y += rowH; // out of sight: not drawn
                continue;
            }
            if (r instanceof String group) {
                p.text(group.startsWith(Textures.ADDON) ? Component.literal(group.substring(Textures.ADDON.length()))
                        : Component.translatable(group), x + 2, y + 4, DIM, false);
                y += 14;
                continue;
            }
            Textures.Item item = (Textures.Item) r;
            int index = items.indexOf(item);
            boolean sel = index == selected, over = mouseX >= x && mouseX < x + w && mouseY >= y && mouseY < y + ROW
                    && mouseY >= listTop && mouseY < listBottom;
            if (sel || over) {
                box(p, x, y, x + w, y + ROW, sel ? CARD : HOVER);
            }
            if (sel) {
                p.fill(x, y + 4, x + 2, y + ROW - 4, ACCENT);
            }
            checker(p, x + 4, y + 2, 16, 16, 4);
            p.blit(item.namespace(), item.path(), x + 4, y + 2, 16, 16, 0, 0, 1, 1, 1, 1, 0xFFFFFFFF);
            Edit e = edits.get(item);
            String name = labels.computeIfAbsent(item, i -> fit(label(i), w - 36)) + (e != null && e.dirty ? " *" : "");
            p.text(Component.literal(name), x + 24, y + 6, sel ? TEXT : SUB, false);
            hits.add(new Hit(x, Math.max(y, listTop), x + w, Math.min(y + ROW, listBottom), () -> select(index), ""));
            y += ROW;
        }
        p.endScissor();
    }

    /** The texture list with a heading over each group. */
    private List<Object> rows() {
        List<Object> rows = new ArrayList<>();
        String group = null;
        for (Textures.Item item : items) {
            if (!item.group().equals(group)) {
                group = item.group();
                rows.add(group.startsWith(Textures.ADDON) ? group : "residuum.page." + group);
            }
            rows.add(item);
        }
        return rows;
    }

    /** A texture's name: its kind from the language file, numbered, or its file name made readable. */
    static String label(Textures.Item item) {
        String prefix = "residuum.texture." + (item.namespace().equals(ResiduumClient.MOD_ID) ? "" : item.namespace() + ".");
        if (Language.getInstance().has(prefix + item.name())) {
            return Component.translatable(prefix + item.name()).getString();
        }
        String stem = switch (item.kind()) {
            case FROST -> "frost";
            case FOG -> "condensation";
            case ICE -> "ice_sheet";
            case PLAIN -> item.name().replaceAll("_\\d+(_s)?$", "$1");
        };
        String digits = item.name().replaceAll("^.*?_(\\d+)(_s)?$", "$1");
        String number = item.kind() == Textures.Kind.FROST || item.kind() == Textures.Kind.FOG ? String.valueOf(item.variant() + 1)
                : item.kind() == Textures.Kind.ICE ? "" : digits.matches("\\d+") ?String.valueOf(Integer.parseInt(digits) + 1) : "";
        String name = Language.getInstance().has(prefix + stem) ? Component.translatable(prefix + stem).getString()
                : Character.toUpperCase(stem.charAt(0)) + stem.substring(1).replace('_', ' ');
        return number.isEmpty() ? name : name + " " + number;
    }

    private void paintTools(Painter p) {
        int x = PAD + side + GAP, y = listTop;
        Object[][] tools = {
                {"✎", "pen", Tool.PEN}, {"⌫", "eraser", Tool.ERASE}, {"▓", "fill", Tool.FILL}, {"◎", "picker", Tool.PICK},
                {String.valueOf(brush), "brush", null}, {"⇋", mirror ? "mirror_on" : "mirror", null}, null,
                {"↶", "undo", null}, {"↷", "redo", null}, {"⇪", "import", null}, {"⟲", "reset", null}};
        for (Object[] t : tools) {
            if (t == null) {
                y += 6;
                continue;
            }
            String key = (String) t[1];
            boolean on = t[2] == tool || key.equals("mirror_on");
            boolean over = mouseX >= x && mouseX < x + TOOL && mouseY >= y && mouseY < y + TOOL;
            box(p, x, y, x + TOOL, y + TOOL, on ? ACCENT : over ? HOVER : CARD);
            String glyph = (String) t[0];
            p.text(Component.literal(glyph), x + (TOOL - font().width(glyph)) / 2, y + 5, on ? 0xFF0D1520 : TEXT, false);
            Runnable action = switch (key) {
                case "brush" -> () -> brush = brush % 3 + 1;
                case "mirror", "mirror_on" -> () -> mirror = !mirror;
                case "undo" -> () -> undo(true);
                case "redo" -> () -> undo(false);
                case "import" -> () -> status = Component.translatable("residuum.editor.drop_png").getString();
                case "reset" -> this::reset;
                default -> () -> tool = (Tool) t[2];
            };
            hits.add(new Hit(x, y, x + TOOL, y + TOOL, action, "residuum.editor.tool." + key));
            y += TOOL + 1;
        }
    }

    private void paintCanvas(Painter p, Edit e) {
        box(p, cx - 3, cy - 3, cx + cw + 3, cy + ch + 3, PANEL);
        Img img = shownImage();
        // While a stroke goes on, the picture goes to the screen 20 times a second, not every frame: a big one is slow to send
        long now = System.nanoTime();
        if (canvasStale && (drag != 1 || now - uploaded > 50_000_000L)) {
            Compat.showTexture(ResiduumClient.MOD_ID, CANVAS, img.w, img.h, img.px);
            canvasStale = false;
            uploaded = now;
            if (drag != 1) {
                colours = used(img);
            }
        }
        int z = zoom(img), iw = img.w * z, ih = img.h * z;
        int ix = cx + (cw - iw) / 2 + panX, iy = cy + (ch - ih) / 2 + panY;
        p.scissor(cx, cy, cx + cw, cy + ch);
        // Only what is in sight of the canvas: a big texture zoomed in would be thousands of squares under it
        int vx0 = Math.max(ix, cx), vy0 = Math.max(iy, cy), vx1 = Math.min(ix + iw, cx + cw), vy1 = Math.min(iy + ih, cy + ch);
        if (vx1 > vx0 && vy1 > vy0) {
            // A cell a pixel of the picture, or a few where they are too small to see
            checker(p, vx0, vy0, vx1 - vx0, vy1 - vy0, z * Math.max(1, (4 + z - 1) / z), ix, iy);
        }
        p.blit(ResiduumClient.MOD_ID, CANVAS, ix, iy, iw, ih, 0, 0, img.w, img.h, img.w, img.h, 0xFFFFFFFF);
        if (z >= 8) {
            for (int i = Math.max(1, (vx0 - ix) / z); i < img.w && ix + i * z < vx1; i++) {
                p.fill(ix + i * z, vy0, ix + i * z + 1, vy1, 0x22000000);
            }
            for (int j = Math.max(1, (vy0 - iy) / z); j < img.h && iy + j * z < vy1; j++) {
                p.fill(vx0, iy + j * z, vx1, iy + j * z + 1, 0x22000000);
            }
        }
        int px = Math.floorDiv(mouseX - ix, z), py = Math.floorDiv(mouseY - iy, z);
        boolean over = inCanvas(mouseX, mouseY) && img.in(px, py);
        if (over && tool != Tool.PICK && tool != Tool.FILL) {
            int b = (brush - 1) / 2;
            p.fill(ix + (px - b) * z, iy + (py - b) * z, ix + (px - b + brush) * z, iy + (py - b + brush) * z, 0x55FFFFFF);
        }
        p.endScissor();
        int below = cy + ch + 4;
        if (frames(e.item)) {
            paintFrames(p, e, below);
            below += 18;
        }
        String where = over ? (px + ", " + py + "  " + String.format(Locale.ROOT, "#%08X", img.get(px, py))) : img.w + " × " + img.h;
        String tip = hits.stream().filter(h -> h.in(mouseX, mouseY) && !h.tip().isEmpty()).map(h -> Component.translatable(h.tip()).getString())
                .findFirst().orElse(status.isEmpty() ? Component.translatable("residuum.editor.hint").getString() : status);
        p.text(Component.literal(fit(where + "   " + tip, cw)), cx, below + 1, DIM, false);
    }

    /** Under the canvas: which sides are frame (a little square, a side lit where it is), the stage, and "auto". */
    private void paintFrames(Painter p, Edit e, int y) {
        int x = cx;
        if (e.item.kind() != Textures.Kind.ICE) {
            p.text(Component.translatable("residuum.editor.frame"), x, y + 4, SUB, false);
            x += font().width(Component.translatable("residuum.editor.frame")) + 4;
            box(p, x, y, x + 16, y + 16, CARD);
            int[][] bars = {{x, y + 3, x + 2, y + 13}, {x + 14, y + 3, x + 16, y + 13}, {x + 3, y + 14, x + 13, y + 16}, {x + 3, y, x + 13, y + 2}};
            String[] names = {"left", "right", "bottom", "top"};
            for (int i = 0; i < 4; i++) {
                int[] b = bars[i];
                int bit = 1 << i;
                p.fill(b[0], b[1], b[2], b[3], (mask & bit) != 0 ? ACCENT : LINE);
                hits.add(new Hit(b[0] - 1, b[1] - 1, b[2] + 1, b[3] + 1, () -> {
                    mask ^= bit;
                    canvasStale = true;
                }, "residuum.editor.side." + names[i]));
            }
            x += 22;
        }
        if (e.item.kind() != Textures.Kind.FOG) {
            p.text(Component.translatable("residuum.editor.stage"), x, y + 4, SUB, false);
            x += font().width(Component.translatable("residuum.editor.stage")) + 4;
            for (int s = 0; s < 4; s++) {
                int st = s;
                boolean on = s == stage;
                box(p, x, y, x + 14, y + 16, on ? ACCENT : CARD);
                p.text(Component.literal(String.valueOf(s + 1)), x + 4, y + 4, on ? 0xFF0D1520 : TEXT, false);
                hits.add(new Hit(x, y, x + 14, y + 16, () -> {
                    stage = st;
                    canvasStale = true;
                }, "residuum.editor.stage_tip"));
                x += 16;
            }
            x += 6;
        }
        String f = frame();
        boolean own = f != null && e.frames.containsKey(f);
        String label = Component.translatable(f == null ? "residuum.editor.picture" : own ? "residuum.editor.touched" : "residuum.editor.worked_out").getString();
        if (own) {
            int bw = font().width(Component.translatable("residuum.editor.auto")) + 8;
            box(p, x, y, x + bw, y + 16, CARD);
            p.text(Component.translatable("residuum.editor.auto"), x + 4, y + 4, TEXT, false);
            hits.add(new Hit(x, y, x + bw, y + 16, () -> {
                begin();
                e.frames.remove(f);
                changed(true);
            }, "residuum.editor.auto_tip"));
            x += bw + 6;
        }
        p.text(Component.literal(fit(label, cx + cw - x)), x, y + 4, DIM, false);
    }

    private void paintColour(Painter p, Edit e) {
        int x = rx, y = listTop;
        box(p, x - 3, y - 3, x + rw + 3, listBottom + 3, PANEL);
        checker(p, x, y, 16, 16, 4);
        p.fill(x, y, x + 16, y + 16, color);
        y += 20;
        int sw = 74, sh = 56;
        // Saturation across, brightness down, for the hue picked: pictures made when they change, each drawn at once.
        // Not a square per cell: the game checks every square drawn against all drawn before it, so thousands crawl
        if (shownHue != hue) {
            int[] sv = new int[64 * 64];
            for (int j = 0; j < 64; j++) {
                for (int i = 0; i < 64; i++) {
                    sv[j * 64 + i] = 0xFF000000 | rgb(hue, i / 63f, 1 - j / 63f);
                }
            }
            Compat.showTexture(ResiduumClient.MOD_ID, SV, 64, 64, sv);
            shownHue = hue;
        }
        if (shownColour != (color & 0xFFFFFF)) {
            int[] alpha = new int[64];
            for (int j = 0; j < 64; j++) {
                alpha[j] = Math.round((1 - j / 63f) * 255) << 24 | color & 0xFFFFFF;
            }
            Compat.showTexture(ResiduumClient.MOD_ID, ALPHA, 1, 64, alpha);
            shownColour = color & 0xFFFFFF;
        }
        p.blit(ResiduumClient.MOD_ID, SV, x, y, sw, sh, 0, 0, 64, 64, 64, 64, 0xFFFFFFFF);
        int mx = x + Math.round(sat * (sw - 1)), my = y + Math.round((1 - bright) * (sh - 1));
        p.fill(mx - 2, my, mx + 3, my + 1, 0xFFFFFFFF);
        p.fill(mx, my - 2, mx + 1, my + 3, 0xFFFFFFFF);
        int hx = x + sw + 4, ax = hx + 14;
        p.blit(ResiduumClient.MOD_ID, HUE, hx, y, 10, sh, 0, 0, 1, 128, 1, 128, 0xFFFFFFFF);
        p.fill(hx - 1, y + Math.round(hue * (sh - 1)), hx + 11, y + Math.round(hue * (sh - 1)) + 1, 0xFFFFFFFF);
        checker(p, ax, y, 10, sh, 5);
        p.blit(ResiduumClient.MOD_ID, ALPHA, ax, y, 10, sh, 0, 0, 1, 64, 1, 64, 0xFFFFFFFF);
        int alphaY = y + Math.round((1 - (color >>> 24) / 255f) * (sh - 1));
        p.fill(ax - 1, alphaY, ax + 11, alphaY + 1, 0xFFFFFFFF);
        int top = y;
        hits.add(new Hit(x, top, x + sw, top + sh, () -> drag = 3, "residuum.editor.saturation"));
        hits.add(new Hit(hx, top, hx + 10, top + sh, () -> drag = 4, "residuum.editor.hue"));
        hits.add(new Hit(ax, top, ax + 10, top + sh, () -> drag = 5, "residuum.editor.opacity"));
        y += sh + 6;
        if (colours == null) {
            colours = used(shownImage());
        }
        y = swatches(p, x, y, "residuum.editor.in_texture", colours);
        y = swatches(p, x, y, "residuum.editor.recent", recent);
        // The effect as it looks with this texture, or a note where it only shows after saving
        int previewH = listBottom - y - 4;
        if (!e.item.setting().isEmpty() && previewH > 40) {
            box(p, x, y, x + rw, y + previewH, CARD);
            p.scissor(x + 2, y + 2, x + rw - 2, y + previewH - 2);
            preview.paint(p, x + 2, y + 2, rw - 4, previewH - 4);
            p.endScissor();
        } else if (!live(e.item)) {
            for (String line : wrap(Component.translatable("residuum.editor.after_save").getString(), rw)) {
                p.text(Component.literal(line), x, y, DIM, false);
                y += 10;
            }
        }
    }

    private int swatches(Painter p, int x, int y, String title, List<Integer> colours) {
        if (colours.isEmpty()) {
            return y;
        }
        p.text(Component.translatable(title), x, y, DIM, false);
        y += 10;
        for (int i = 0; i < colours.size(); i++) {
            int sx = x + i % 10 * 11, sy = y + i / 10 * 11, c = colours.get(i);
            checker(p, sx, sy, 10, 10, 5);
            p.fill(sx, sy, sx + 10, sy + 10, c);
            hits.add(new Hit(sx, sy, sx + 10, sy + 10, () -> pick(c, true), "residuum.editor.swatch"));
        }
        return y + (colours.size() + 9) / 10 * 11 + 4;
    }

    /** The colours a picture has, the most used first, up to 20, clear left out. */
    private static List<Integer> used(Img img) {
        Map<Integer, Integer> count = new LinkedHashMap<>();
        for (int c : img.px) {
            if (c >>> 24 != 0) {
                count.merge(c, 1, Integer::sum);
            }
        }
        return count.entrySet().stream().sorted((a, b) -> b.getValue() - a.getValue()).limit(20).map(Map.Entry::getKey).toList();
    }

    /** A grey checkerboard under see-through colour, cells `cell` pixels across: the one picture, a few draws of it. */
    private static void checker(Painter p, int x, int y, int w, int h, int cell) {
        checker(p, x, y, w, h, cell, x, y);
    }

    /** The same with its cells counted from ox, oy, so they line up with a picture's pixels drawn from there. */
    private static void checker(Painter p, int x, int y, int w, int h, int cell, int ox, int oy) {
        float scale = cell / 8f;
        int period = 2 * cell;
        // As much as the picture holds past the offset into a period, in whole periods so the next draw lines up
        int tile = Math.max(period, (int) ((CHECKER_SIZE - 16) * scale) / period * period);
        for (int j = 0; j < h; j += tile) {
            for (int i = 0; i < w; i += tile) {
                int tw = Math.min(tile, w - i), th = Math.min(tile, h - j);
                float u = Math.floorMod(x + i - ox, period) / scale, v = Math.floorMod(y + j - oy, period) / scale;
                p.blit(ResiduumClient.MOD_ID, CHECKER, x + i, y + j, tw, th, u, v, Math.round(tw / scale), Math.round(th / scale),
                        CHECKER_SIZE, CHECKER_SIZE, 0xFFFFFFFF);
            }
        }
    }

    /** Pixels on screen per pixel of the picture: as big as fits, then the wheel's steps in or out. */
    private int zoom(Img img) {
        int fit = Math.max(1, Math.min(cw / img.w, ch / img.h));
        return Math.clamp(fit + zoomSteps * Math.max(1, fit / 4), 1, 64);
    }

    private boolean inCanvas(double x, double y) {
        return x >= cx && x < cx + cw && y >= cy && y < cy + ch;
    }

    private int[] pixelAt(double x, double y) {
        Img img = shownImage();
        int z = zoom(img), ix = cx + (cw - img.w * z) / 2 + panX, iy = cy + (ch - img.h * z) / 2 + panY;
        return new int[] {(int) Math.floor((x - ix) / z), (int) Math.floor((y - iy) / z)};
    }

    // --- Mouse and keys ---

    @Override
    public void mouseMoved(double x, double y) {
        mouseX = (int) x;
        mouseY = (int) y;
        super.mouseMoved(x, y);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (super.mouseClicked(event, doubleClick)) {
            return true;
        }
        double x = event.x(), y = event.y();
        mouseX = (int) x;
        mouseY = (int) y;
        if (hex.isFocused()) {
            hex.setFocused(false);
            this.setFocused(null);
        }
        if (inCanvas(x, y)) {
            if (event.button() == 2 || space) {
                drag = 2;
            } else if (event.button() == 1) {
                int[] px = pixelAt(x, y);
                if (shownImage().in(px[0], px[1])) {
                    pick(shownImage().get(px[0], px[1]), true);
                }
            } else if (event.button() == 0) {
                int[] px = pixelAt(x, y);
                if (tool == Tool.PICK) {
                    paintAt(px[0], px[1]);
                    return true;
                }
                if (!shownImage().in(px[0], px[1])) {
                    return true;
                }
                begin();
                lastPx = Integer.MIN_VALUE;
                paintAt(px[0], px[1]);
                remember(tool == Tool.ERASE ? 0 : color);
                changed(tool == Tool.FILL);
                drag = tool == Tool.FILL ? 0 : 1;
            }
            return true;
        }
        for (Hit h : List.copyOf(hits)) {
            if (h.in(x, y)) {
                h.action().run();
                colourDrag(x, y);
                return true;
            }
        }
        return false;
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
        mouseX = (int) event.x();
        mouseY = (int) event.y();
        switch (drag) {
            case 1 -> {
                int[] px = pixelAt(event.x(), event.y());
                paintAt(px[0], px[1]);
                changed(false);
            }
            case 2 -> {
                panX += (int) Math.round(dx);
                panY += (int) Math.round(dy);
            }
            case 3, 4, 5 -> colourDrag(event.x(), event.y());
            default -> {
                return super.mouseDragged(event, dx, dy);
            }
        }
        return true;
    }

    /** Picks the colour off the square, the hue bar or the opacity bar under the mouse, while dragging on one. */
    private void colourDrag(double x, double y) {
        int top = listTop + 20, sw = 74, sh = 56, hx = rx + sw + 4;
        float alpha = (color >>> 24) / 255f;
        float down = (float) Math.clamp((y - top) / (sh - 1), 0, 1);
        switch (drag) {
            case 3 -> {
                sat = (float) Math.clamp((x - rx) / (sw - 1), 0, 1);
                bright = 1 - down;
                fromHsv(alpha == 0 ? 1 : alpha);
            }
            case 4 -> {
                hue = Math.min(down, 0.999f);
                fromHsv(alpha == 0 ? 1 : alpha);
            }
            case 5 -> fromHsv(1 - down);
            default -> {
            }
        }
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        if (drag == 1) {
            changed(true);
        }
        drag = 0;
        lastPx = Integer.MIN_VALUE;
        return super.mouseReleased(event);
    }

    @Override
    public boolean mouseScrolled(double x, double y, double scrollX, double scrollY) {
        if (inCanvas(x, y) && scrollY != 0) {
            zoomSteps = Math.clamp(zoomSteps + (scrollY > 0 ? 1 : -1), -8, 32);
            return true;
        }
        if (x >= PAD && x < PAD + side && scrollY != 0) {
            listScroll -= (float) scrollY * 30;
            return true;
        }
        return super.mouseScrolled(x, y, scrollX, scrollY);
    }

    @Override
    public boolean keyPressed(KeyEvent key) {
        if (getFocused() instanceof EditBox box && box.isFocused()) {
            return super.keyPressed(key);
        }
        int k = key.input();
        boolean ctrl = key.hasControlDown();
        if (Compat.isUndo(key)) {
            undo(true);
            return true;
        }
        if (ctrl && (k == 89 || k == 90 && key.hasShiftDown())) {
            undo(false);
            return true;
        }
        if (ctrl && k == 83) {
            save();
            return true;
        }
        switch (k) {
            case 66 -> tool = Tool.PEN;
            case 69 -> tool = Tool.ERASE;
            case 70 -> tool = Tool.FILL;
            case 73 -> tool = Tool.PICK;
            case 77 -> mirror = !mirror;
            case 91 -> brush = Math.max(1, brush - 1);
            case 93 -> brush = Math.min(3, brush + 1);
            case 32 -> space = true;
            case 264 -> select(selected + 1);
            case 265 -> select(selected - 1);
            default -> {
                return super.keyPressed(key);
            }
        }
        return true;
    }

    @Override
    public boolean keyReleased(KeyEvent key) {
        if (key.input() == 32) {
            space = false;
        }
        return super.keyReleased(key);
    }
}
