package com.w1z4r_d.residuum.compat;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.BlockModelPart;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;

/** API differences between Minecraft versions (mc1219). */
public final class Compat {
    private static final Map<String, RenderType> RENDER_TYPES = new HashMap<>();
    private static final Map<String, KeyMapping.Category> CATEGORIES = new HashMap<>();
    /** Called from LevelRendererMixin: 1.21.9 Fabric API has no world render event. */
    public static BiConsumer<PoseStack, SubmitNodeCollector> levelRenderCallback;

    private Compat() {
    }

    /** A key mapping, not yet registered: the loader registers it. */
    public static KeyMapping newKey(String name, int key, String namespace, String category) {
        return new KeyMapping(name, InputConstants.Type.KEYSYM, key,
                category(namespace, category));
    }

    /** A category can only be registered once, but several keys share it. */
    private static KeyMapping.Category category(String namespace, String path) {
        return CATEGORIES.computeIfAbsent(namespace + ":" + path,
                k -> KeyMapping.Category.register(ResourceLocation.fromNamespaceAndPath(namespace, path)));
    }

    public static void setScreen(Minecraft minecraft, Screen screen) {
        minecraft.setScreen(screen);
    }

    public static void onLevelRender(BiConsumer<PoseStack, SubmitNodeCollector> callback) {
        levelRenderCallback = callback;
    }

    /**
     * Submits translucent quads textured with assets/namespace/path, lit by the lightmap. Dense: writing depth, so that
     * what is drawn after them behind them (clouds, weather) stays behind them; else they hide nothing, so water, stained
     * glass and the other overlays behind them still show: drawn as a banner's pattern is.
     */
    public static void submitTranslucent(SubmitNodeCollector collector, PoseStack poseStack, String namespace, String path,
                                         boolean dense, SubmitNodeCollector.CustomGeometryRenderer renderer) {
        RenderType type = RENDER_TYPES.computeIfAbsent((dense ? "dense:" : "") + namespace + ":" + path, k -> dense
                ? RenderType.entityTranslucent(ResourceLocation.fromNamespaceAndPath(namespace, path))
                : RenderType.entityNoOutline(ResourceLocation.fromNamespaceAndPath(namespace, path)));
        collector.submitCustomGeometry(poseStack, type, renderer);
    }

    /** Submits glowing quads in the colours of their corners, added onto what is behind them like a lightning bolt. */
    public static void submitLightning(SubmitNodeCollector collector, PoseStack poseStack,
                                       SubmitNodeCollector.CustomGeometryRenderer renderer) {
        collector.submitCustomGeometry(poseStack, RenderType.lightning(), renderer);
    }

    /** Ctrl+Z, by the key's place on the keyboard as vanilla's copy and paste go (GLFW_KEY_Z). */
    public static boolean isUndo(net.minecraft.client.input.KeyEvent key) {
        return key.input() == 90 && key.hasControlDown() && !key.hasShiftDown();
    }

    /** Arrows of every kind and tridents. */
    public static boolean isArrow(Entity entity) {
        return entity instanceof net.minecraft.world.entity.projectile.AbstractArrow;
    }

    public static boolean isSnowball(Entity entity) {
        return entity.getType() == EntityType.SNOWBALL;
    }

    public static boolean isLightning(Entity entity) {
        return entity.getType() == EntityType.LIGHTNING_BOLT;
    }

    /**
     * Submits quads textured with assets/namespace/path drawn right on a block surface, like the vanilla block
     * cracks: depth-biased instead of lifted off the surface, lit by the lightmap, cut out where alpha is low.
     */
    public static void submitDecal(SubmitNodeCollector collector, PoseStack poseStack, String namespace, String path,
                                   SubmitNodeCollector.CustomGeometryRenderer renderer) {
        RenderType type = RENDER_TYPES.computeIfAbsent("decal:" + namespace + ":" + path,
                k -> RenderType.textPolygonOffset(ResourceLocation.fromNamespaceAndPath(namespace, path)));
        collector.submitCustomGeometry(poseStack, type, renderer);
    }

    /**
     * Geometry that multiplies what is under it, like the cracks of a block being broken: the block's own texture
     * shows through, darkened or lightened by the texture's colour (mid grey changes nothing).
     */
    public static void submitMultiply(SubmitNodeCollector collector, PoseStack poseStack, String namespace, String path,
                                      SubmitNodeCollector.CustomGeometryRenderer renderer) {
        RenderType type = RENDER_TYPES.computeIfAbsent("multiply:" + namespace + ":" + path,
                k -> RenderType.crumbling(ResourceLocation.fromNamespaceAndPath(namespace, path)));
        collector.submitCustomGeometry(poseStack, type, renderer);
    }

    /** Opaque cut-out geometry lit like an entity: under shaders it is drawn with the solid world, which packs reflect. */
    public static void submitSolid(SubmitNodeCollector collector, PoseStack poseStack, String namespace, String path,
                                   SubmitNodeCollector.CustomGeometryRenderer renderer) {
        RenderType type = RENDER_TYPES.computeIfAbsent("solid:" + namespace + ":" + path,
                k -> RenderType.entityCutoutNoCull(ResourceLocation.fromNamespaceAndPath(namespace, path)));
        collector.submitCustomGeometry(poseStack, type, renderer);
    }

    private static final Direction[] FACES = {null, Direction.DOWN, Direction.UP, Direction.NORTH, Direction.SOUTH,
            Direction.WEST, Direction.EAST};

    /**
     * The faces of state's block model, each as {direction ordinal, then x, y, z of its four corners} in block-local
     * coordinates: the shape the player sees, which for fences and walls is not the block's outline shape.
     */
    public static List<float[]> modelQuads(BlockState state) {
        List<float[]> quads = new ArrayList<>();
        for (BlockModelPart part : Minecraft.getInstance().getBlockRenderer().getBlockModel(state)
                .collectParts(RandomSource.create(42L))) {
            for (Direction cull : FACES) {
                for (BakedQuad quad : part.getQuads(cull)) {
                    int[] vertices = quad.vertices();
                    int stride = vertices.length / 4;
                    float[] q = new float[13];
                    q[0] = quad.direction().ordinal();
                    for (int i = 0; i < 4; i++) {
                        for (int k = 0; k < 3; k++) {
                            q[1 + i * 3 + k] = Float.intBitsToFloat(vertices[i * stride + k]);
                        }
                    }
                    quads.add(q);
                }
            }
        }
        return quads;
    }

    public static Vec3 cameraPos(Minecraft minecraft) {
        return minecraft.gameRenderer.getMainCamera().getPosition();
    }

    public static void overlayMessage(Minecraft minecraft, Component message) {
        if (minecraft.player != null) {
            minecraft.player.displayClientMessage(message, true);
        }
    }

    public static TagKey<Block> blockTag(String namespace, String path) {
        return TagKey.create(Registries.BLOCK, ResourceLocation.fromNamespaceAndPath(namespace, path));
    }

    /** A widget that draws, each frame, whatever paint draws through the Painter it is given (the settings preview). */
    public static net.minecraft.client.gui.components.AbstractWidget canvas(int x, int y, int width, int height,
                                                                         java.util.function.Consumer<com.w1z4r_d.residuum.gui.Painter> paint) {
        PaintedWidget canvas = new PaintedWidget(x, y, width, height, Component.empty()) {
            @Override
            protected void paint(com.w1z4r_d.residuum.gui.Painter painter, int mouseX, int mouseY) {
                paint.accept(painter);
            }
        };
        canvas.active = false;
        return canvas;
    }

    /** The texture of a shield with no pattern on it. */
    public static final String SHIELD_TEXTURE = "textures/entity/shield_base_nopattern.png";

    /**
     * Shows argb pixels (w x h, row by row) as the texture namespace:path, in the world and on screens, until it is
     * released or the resources reload: the texture editor's live view.
     */
    public static void showTexture(String namespace, String path, int w, int h, int[] argb) {
        com.mojang.blaze3d.platform.NativeImage image = new com.mojang.blaze3d.platform.NativeImage(w, h, false);
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                image.setPixel(x, y, argb[y * w + x]);
            }
        }
        Minecraft.getInstance().getTextureManager().register(ResourceLocation.fromNamespaceAndPath(namespace, path),
                new net.minecraft.client.renderer.texture.DynamicTexture(() -> namespace + ":" + path, image));
    }

    /** Lets the texture at namespace:path go back to the resource packs' (see showTexture). */
    public static void releaseTexture(String namespace, String path) {
        Minecraft.getInstance().getTextureManager().release(ResourceLocation.fromNamespaceAndPath(namespace, path));
    }
}
