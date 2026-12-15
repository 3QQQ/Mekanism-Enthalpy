package dev.mekenthalpy.client;

import com.mojang.blaze3d.platform.NativeImage;
import dev.mekenthalpy.Enthalpy;
import dev.mekenthalpy.miner.ProspectorSurvey;
import dev.mekenthalpy.miner.ProspectorSurvey.Cell;
import dev.mekenthalpy.miner.ProspectorSurvey.Result;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;

/** Regional composition symbols for MKE, projected column samples for IE. Only server-issued targets are selectable. */
final class ProspectorMap implements AutoCloseable {
    static final int SPAN = ProspectorSurvey.SPAN;
    private final int[] targets = new int[SPAN * SPAN];
    private static final int PIXELS = SPAN + 1;
    private static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath(Enthalpy.MOD_ID, "dynamic/prospector");
    private final int[] raster = new int[PIXELS * PIXELS];
    private DynamicTexture texture;

    record Pigment(ResourceLocation id, int color, int weight, boolean visible) {}

    static int edge(int index, int side) {
        return index * SPAN / side;
    }

    static int cellAt(int pixel, int side) {
        return ((pixel + 1) * side - 1) / SPAN;
    }

    void update(Result data, List<List<Pigment>> minerals, boolean dark) {
        int side = data.size();
        int empty = dark ? 0xFF101A1C : 0xFFE5EEED;
        int pending = dark ? 0xFF202A2D : 0xFFB0BEBD;
        int grid = dark ? 0xFF2A4244 : 0xFF889B9C;
        Arrays.fill(raster, data.projected() ? empty : pending);
        Arrays.fill(targets, -1);
        if (!data.projected()) {
            for (int i = 0; i < data.cells().size(); i++) {
                int left = edge(i % side, side) + 1;
                int top = edge(i / side, side) + 1;
                int width = edge(i % side + 1, side) - left;
                int height = edge(i / side + 1, side) - top;
                for (int y = top; y < top + height; y++) {
                    Arrays.fill(raster, y * PIXELS + left, y * PIXELS + left + width, empty);
                }
                var cell = data.cells().get(i);
                if (minerals.get(i).stream().anyMatch(Pigment::visible)) {
                    plot(cell, minerals.get(i), left, top, width, height, data.width(), empty, dark);
                }
            }
        }
        for (int i = 0; i <= side; i++) {
            int line = edge(i, side);
            Arrays.fill(raster, line * PIXELS, (line + 1) * PIXELS, grid);
            for (int y = 0; y < PIXELS; y++) raster[y * PIXELS + line] = grid;
        }
        if (data.projected()) drawCoverage(data, minerals, dark, empty, grid);
        if (texture == null) {
            texture = new DynamicTexture(PIXELS, PIXELS, false);
            Minecraft.getInstance().getTextureManager().register(TEXTURE, texture);
        }
        NativeImage image = texture.getPixels();
        if (image == null) return;
        for (int y = 0; y < PIXELS; y++) {
            for (int x = 0; x < PIXELS; x++) {
                int rgb = raster[y * PIXELS + x];
                image.setPixelRGBA(x, y, (rgb & 0xFF00FF00) | ((rgb & 255) << 16) | ((rgb >>> 16) & 255));
            }
        }
        texture.upload();
    }

    int target(int x, int y) {
        return targets[y * SPAN + x];
    }

    private void drawCoverage(Result data, List<List<Pigment>> minerals, boolean dark, int background, int grid) {
        // Draw only surveyed columns. In an overlap, interleave colours according to IE's
        // actual draw weights. A filter only changes visibility, never a point's mixture.
        var colors = new ArrayList<int[]>(minerals.size());
        for (var group : minerals) {
            colors.add(group.stream().filter(Pigment::visible).mapToInt(p -> contrast(p.color, dark)).toArray());
        }
        for (int i = 0; i < data.traces().size(); i++) {
            var trace = data.traces().get(i);
            int pixel = trace.pixel(), x = pixel % SPAN, y = pixel / SPAN;
            int total = 0;
            for (var part : trace.parts()) {
                if (colors.get(part.body()).length > 0) total += part.weight();
            }
            if (total == 0) continue;
            int mark = ((x * 13 + y * 7) % 16) * total / 16;
            for (var part : trace.parts()) {
                int[] palette = colors.get(part.body());
                if (palette.length == 0) continue;
                mark -= part.weight();
                if (mark >= 0) continue;
                targets[pixel] = i;
                int color = palette[(x + 3 * y + y / 2) % palette.length];
                // Discrete phosphor dots and a subdued footprint keep even a dense
                // multi-deposit field legible. Preserve grid lines below the reading.
                int at = y * PIXELS + x;
                int band = part.strength() / 64;
                boolean dot = ((x + (y / 2)) & 1) == 0 && (y & 1) == 0;
                int alpha = dot ? 160 + 30 * band : 42 + 20 * band;
                if (raster[at] == grid) alpha = alpha / 2;
                if (data.cells().get(part.body()).remaining() == 0) alpha /= 3;
                raster[at] = blend(raster[at] == grid ? grid : background, color, alpha);
                break;
            }
        }
    }

    private static int blend(int base, int tint, int alpha) {
        int rb = ((base & 0xFF00FF) * (256 - alpha) + (tint & 0xFF00FF) * alpha) >>> 8 & 0xFF00FF;
        int g = ((base & 0x00FF00) * (256 - alpha) + (tint & 0x00FF00) * alpha) >>> 8 & 0x00FF00;
        return 0xFF000000 | rb | g;
    }

    private void plot(Cell cell, List<Pigment> parts, int left, int top, int width, int height,
            int regionWidth, int empty, boolean dark) {
        // For a regional provider only the aggregate composition is known.
        long seed = Math.floorDiv(cell.point().getX(), regionWidth) * 0x9E3779B97F4A7C15L
                ^ Math.floorDiv(cell.point().getZ(), regionWidth) * 0x632BE59BD9B4E019L
                ^ cell.deposit().hashCode();
        var random = new Random(seed);
        double angle = random.nextDouble() * Math.PI;
        double cos = Math.cos(angle), sin = Math.sin(angle);
        double centerX = (width - 1) * (0.38 + random.nextDouble() * 0.24);
        double centerY = (height - 1) * (0.38 + random.nextDouble() * 0.24);
        double grade = cell.grade() == 0 ? 1 : Math.clamp(cell.grade() / 100.0, 0.65, 1.35);
        double total = parts.stream().mapToDouble(Pigment::weight).sum();
        if (total <= 0) return;
        int density = (int) (width * height * 0.16 * grade);
        for (var part : parts) {
            if (part.weight <= 0) continue;
            // Always place all materials before masking. Toggling a row cannot move a dot or change its share.
            int dots = Math.max(4, (int) Math.round(density * part.weight / total));
            double shift = random.nextDouble() * 0.4 - 0.2;
            int pigment = part.visible ? contrast(part.color, dark) : 0;
            for (int i = 0; i < dots; i++) {
                for (int attempt = 0; attempt < 6; attempt++) {
                    double a = random.nextGaussian() * 0.24 + shift;
                    double b = random.nextGaussian() * 0.14 + 0.055 * Math.sin(10 * a);
                    int x = (int) Math.round(centerX + (a * cos - b * sin) * width);
                    int y = (int) Math.round(centerY + (a * sin + b * cos) * height);
                    if (x < 0 || x >= width || y < 0 || y >= height) continue;
                    int at = (top + y) * PIXELS + left + x;
                    if (raster[at] != empty) continue;
                    raster[at] = pigment;
                    break;
                }
            }
        }
        if (parts.stream().anyMatch(part -> !part.visible)) {
            for (int y = top; y < top + height; y++) {
                for (int i = y * PIXELS + left; i < y * PIXELS + left + width; i++) {
                    if (raster[i] == 0) raster[i] = empty;
                }
            }
        }
    }

    static int contrast(int color, boolean dark) {
        int red = color >> 16 & 255, green = color >> 8 & 255, blue = color & 255;
        int max = Math.max(red, Math.max(green, blue));
        if (!dark && Math.min(red, Math.min(blue, green)) > 188) return 0xFF000000 | ((color & 0xFEFEFE) >> 1);
        if (dark && max < 66) return blend(0xFFBFBFBF, color, 126);
        if (dark && max < 240) {
            float gain = Math.min(1.8F, 240F / max);
            return 0xFF000000 | (int) (red * gain) << 16 | (int) (green * gain) << 8 | (int) (blue * gain);
        }
        return color;
    }

    void draw(GuiGraphics graphics, int x, int y) {
        if (texture != null) graphics.blit(TEXTURE, x, y, 0, 0, PIXELS, PIXELS, PIXELS, PIXELS);
    }

    @Override
    public void close() {
        if (texture != null) Minecraft.getInstance().getTextureManager().release(TEXTURE);
        texture = null;
    }
}
