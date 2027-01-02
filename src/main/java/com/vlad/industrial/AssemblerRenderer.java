package com.vlad.industrial;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * The assembly machine: the still frame comes from the model, and here the gantry, the laser and the item being
 * printed are drawn. Positions are in pixels from the corner of the master block, facing north.
 */
public class AssemblerRenderer extends MachineRenderer<AssemblerBlockEntity> {
    private static final ResourceLocation PARTS = ResourceLocation.fromNamespaceAndPath(IndustrialMod.MODID,
            "textures/block/assembler_parts.png");
    /** Centre of the bed, its top, and the largest size of a print. */
    private static final float CX = 8, CZ = 8, BED = 17.2F, SIZE = 8.5F;

    /** An item model reduced to vertices (x, y, z, u, v), with its bounds. */
    private record Shape(List<float[][]> quads, float minX, float maxX, float minY, float maxY, float minZ,
                         float maxZ) {
    }

    private static final Map<BakedModel, Shape> SHAPES = new WeakHashMap<>();

    public AssemblerRenderer() {
        super("assembler");
    }

    @Override
    public void render(AssemblerBlockEntity machine, float partialTick, PoseStack poses, MultiBufferSource buffers,
                       int light, int overlay) {
        super.render(machine, partialTick, poses, buffers, light, overlay);
        var state = machine.getBlockState();
        if (!(state.getBlock() instanceof MultiBlock block) || block.part(state) != block.masterPart()
                || machine.getLevel() == null) {
            return;
        }
        float time = (machine.getLevel().getGameTime() % 24000) + partialTick;

        float done = 0;
        ItemStack item = ItemStack.EMPTY;
        for (var holder : AssemblingRecipe.all(machine.getLevel())) {
            if (holder.id().toString().equals(machine.shownRecipe())) {
                item = holder.value().result();
                done = Mth.clamp(machine.shownProgress(partialTick) / holder.value().ticks(), 0, 1);
            }
        }
        // A finished item stays on the bed for a moment, then the next one starts.
        float since = machine.sinceDone(partialTick);
        boolean finale = since < 30 && machine.doneRecipe().equals(machine.shownRecipe());
        if (finale) {
            done = 1;
        }
        boolean printing = machine.isPrinting() && !finale && !item.isEmpty();

        poses.pushPose();
        poses.translate(0.5, 0, 0.5);
        float turn = switch (state.getValue(MultiBlock.FACING)) {
            case SOUTH -> 180;
            case WEST -> 90;
            case EAST -> 270;
            default -> 0;
        };
        poses.mulPose(Axis.YP.rotationDegrees(turn));
        poses.scale(1 / 16F, 1 / 16F, 1 / 16F);

        Shape shape = done > 0 && !item.isEmpty() ? shape(item, machine) : null;
        float scale = 0, height = 0, width = 6, depth = 1.5F, thick = 1;
        if (shape != null && !shape.quads.isEmpty()) {
            float span = Math.max(0.01F, Math.max(shape.maxX - shape.minX, shape.maxY - shape.minY));
            scale = SIZE / span;
            // Flat item sprites are thickened, so that they read as solid parts.
            thick = shape.maxZ - shape.minZ < 0.2F ? 3 : 1;
            height = (shape.maxY - shape.minY) * scale;
            width = (shape.maxX - shape.minX) * scale;
            depth = (shape.maxZ - shape.minZ) * scale * thick;
        }
        float top = BED + height * done;

        // The head zigzags over the layer and the gantry rises with it.
        float phase = PrinterSounds.phase(machine.getBlockPos(), machine.getLevel().getGameTime(), partialTick);
        int at = (int) phase, next = (at + 1) % PrinterMotion.X.length;
        float swing = printing ? Mth.lerp(phase - at, PrinterMotion.X[at], PrinterMotion.X[next]) : -1.4F;
        float headX = CX + swing * width / 2;
        float headZ = CZ + (printing ? Mth.lerp(phase - at, PrinterMotion.Z[at], PrinterMotion.Z[next]) * depth * 0.4F : 0);
        float tip = (done > 0 && !finale ? top : BED + 7) + 1.4F;

        VertexConsumer parts = buffers.getBuffer(RenderType.entityCutoutNoCull(PARTS));
        // Gantry rails and carriages.
        box(poses, parts, -6, tip + 2.6F, headZ - 2.2F, 22, tip + 3.6F, headZ - 1.2F, 16, 16, light);
        box(poses, parts, -6, tip + 2.6F, headZ + 1.2F, 22, tip + 3.6F, headZ + 2.2F, 16, 16, light);
        box(poses, parts, -7, tip + 1.6F, headZ - 3, -4.5F, tip + 4.6F, headZ + 3, 16, 0, light);
        box(poses, parts, 20.5F, tip + 1.6F, headZ - 3, 23, tip + 4.6F, headZ + 3, 16, 0, light);
        // Print head, fan and nozzle.
        box(poses, parts, headX - 3, tip + 1.8F, headZ - 2.8F, headX + 3, tip + 5.4F, headZ + 2.8F, 0, 0, light);
        box(poses, parts, headX - 2, tip + 2.3F, headZ - 3.2F, headX + 2, tip + 4.9F, headZ - 2.8F, 16, 0, light);
        box(poses, parts, headX - 1.5F, tip + 0.9F, headZ - 1.5F, headX + 1.5F, tip + 1.8F, headZ + 1.5F, 0, 16, light);
        box(poses, parts, headX - 0.6F, tip, headZ - 0.6F, headX + 0.6F, tip + 0.9F, headZ + 0.6F, 0, 16, light);

        if (shape != null && scale > 0) {
            float cut = shape.minY + (shape.maxY - shape.minY) * done;
            float midX = (shape.minX + shape.maxX) / 2, midZ = (shape.minZ + shape.maxZ) / 2;
            poses.pushPose();
            poses.translate(CX, BED, CZ);
            poses.scale(scale, scale, scale * thick);
            poses.translate(-midX, -shape.minY, -midZ);
            VertexConsumer atlas = buffers.getBuffer(RenderType.entityCutoutNoCull(InventoryMenu.BLOCK_ATLAS));
            slice(poses, atlas, shape, shape.minY - 1, cut, 255, 255, 255, 255, light);
            if (printing && done < 1) {
                VertexConsumer glow = buffers.getBuffer(RenderType.entityTranslucentEmissive(InventoryMenu.BLOCK_ATLAS));
                poses.translate(midX, 0, midZ);
                poses.scale(1.02F, 1, 1.06F);
                poses.translate(-midX, 0, -midZ);
                // Fresh material is white hot at the top and cools down to orange below.
                float px = 1 / scale;
                slice(poses, glow, shape, cut - 0.35F * px, cut, 255, 236, 170, 240, LightTexture.FULL_BRIGHT);
                slice(poses, glow, shape, cut - 0.9F * px, cut - 0.35F * px, 255, 140, 40, 190, LightTexture.FULL_BRIGHT);
                slice(poses, glow, shape, cut - 1.8F * px, cut - 0.9F * px, 230, 80, 20, 100, LightTexture.FULL_BRIGHT);
                // A faint hologram of what is still to come.
                VertexConsumer ghost = buffers.getBuffer(RenderType.entityTranslucentEmissive(InventoryMenu.BLOCK_ATLAS));
                slice(poses, ghost, shape, cut, shape.maxY + 1, 90, 200, 255,
                        38 + (int) (14 * Mth.sin(time * 0.2F)), LightTexture.FULL_BRIGHT);
            }
            poses.popPose();
        }

        if (printing) {
            // Additive shells around a thin core give the soft blur of a laser.
            VertexConsumer glow = buffers.getBuffer(RenderType.lightning());
            float flicker = 0.85F + 0.15F * Mth.sin(time * 7.3F);
            beam(poses, glow, headX, headZ, top, tip, 0.14F, 255, 245, 220, (int) (235 * flicker));
            beam(poses, glow, headX, headZ, top, tip, 0.35F, 255, 150, 50, (int) (110 * flicker));
            beam(poses, glow, headX, headZ, top, tip, 0.75F, 255, 100, 30, (int) (40 * flicker));
            for (int i = 3; i >= 1; i--) {
                float r = 0.35F * i * flicker;
                cube(poses, glow, headX - r, top - r * 0.5F, headZ - r, headX + r, top + r * 0.5F, headZ + r,
                        255, 190 - i * 30, 90 - i * 20, 150 / i);
            }
            // Sparks thrown from the melt point.
            RandomSource random = RandomSource.create();
            for (int i = 0; i < 10; i++) {
                float age = (time * 0.11F + i * 0.1F) % 1;
                random.setSeed(machine.getBlockPos().asLong() + i * 31L + (long) (time * 0.11F + i * 0.1F));
                float angle = random.nextFloat() * Mth.TWO_PI, speed = 1.5F + random.nextFloat() * 2.5F;
                float x = headX + Mth.cos(angle) * speed * age, z = headZ + Mth.sin(angle) * speed * age;
                float y = Math.max(BED, top + age * 2.5F - age * age * 5);
                cube(poses, glow, x - 0.16F, y - 0.16F, z - 0.16F, x + 0.16F, y + 0.16F, z + 0.16F,
                        255, 200, 90, (int) (220 * (1 - age)));
            }
        }
        if (finale) {
            // A green scan rises through the finished item.
            VertexConsumer glow = buffers.getBuffer(RenderType.lightning());
            float y = BED + height * Math.min(1, since / 20F);
            cube(poses, glow, CX - width / 2 - 1, y, CZ - depth / 2 - 1, CX + width / 2 + 1, y + 0.25F,
                    CZ + depth / 2 + 1, 90, 255, 140, (int) (150 * (1 - since / 30F)));
        }
        // The front glass slides down from the top beam.
        boolean closed = state.getValue(AssemblerBlock.CLOSED);
        float[] slide = GLASS.computeIfAbsent(machine, key -> new float[]{closed ? 1 : 0, time});
        float step = Math.min(1, Math.abs(time - slide[1]) * 0.08F);
        slide[0] = Mth.clamp(slide[0] + (closed ? step : -step), 0, 1);
        slide[1] = time;
        float low = 29 - 14 * Math.max(0.08F, slide[0]);
        VertexConsumer pane = buffers.getBuffer(RenderType.entityTranslucent(PARTS));
        glass(poses, pane, -3, low, -7, 19, 29, -6.5F, light);
        box(poses, buffers.getBuffer(RenderType.entityCutoutNoCull(PARTS)), -3, low - 0.8F, -7.3F, 19, low, -6.4F,
                16, 16, light);
        poses.popPose();
    }

    private static final Map<AssemblerBlockEntity, float[]> GLASS = new WeakHashMap<>();

    private static void glass(PoseStack poses, VertexConsumer buffer, float x0, float y0, float z0, float x1,
                              float y1, float z1, int light) {
        float[][] corners = {{x0, y0, z0, 0, 1}, {x0, y1, z0, 0, 0}, {x1, y1, z0, 1, 0}, {x1, y0, z0, 1, 1}};
        for (float[] c : corners) {
            vertex(poses, buffer, c[0], c[1], c[2], c[3] * 0.5F, (32 + c[4] * 16) / 48F, 255, 255, 255, 255, light,
                    0, 0, -1);
        }
    }

    private static Shape shape(ItemStack stack, AssemblerBlockEntity machine) {
        BakedModel model = Minecraft.getInstance().getItemRenderer().getModel(stack, machine.getLevel(), null, 0);
        return SHAPES.computeIfAbsent(model, key -> {
            List<BakedQuad> baked = new ArrayList<>();
            RandomSource random = RandomSource.create(42);
            for (Direction side : Direction.values()) {
                baked.addAll(key.getQuads(null, side, random));
            }
            baked.addAll(key.getQuads(null, null, random));
            List<float[][]> quads = new ArrayList<>();
            float[] min = {9, 9, 9}, max = {-9, -9, -9};
            // A sprite item is thin. Its flat faces cover transparent pixels too, so its size comes from the edges.
            boolean flat = baked.stream().allMatch(q -> {
                int[] data = q.getVertices();
                for (int i = 0; i < 4; i++) {
                    if (Math.abs(Float.intBitsToFloat(data[i * data.length / 4 + 2]) - 0.5F) > 0.1F) {
                        return false;
                    }
                }
                return true;
            });
            for (BakedQuad quad : baked) {
                int[] data = quad.getVertices();
                int stride = data.length / 4;
                float[][] corners = new float[4][];
                for (int i = 0; i < 4; i++) {
                    int at = i * stride;
                    corners[i] = new float[]{Float.intBitsToFloat(data[at]), Float.intBitsToFloat(data[at + 1]),
                            Float.intBitsToFloat(data[at + 2]), Float.intBitsToFloat(data[at + 4]),
                            Float.intBitsToFloat(data[at + 5])};
                    if (!flat || quad.getDirection().getAxis() != Direction.Axis.Z) {
                        for (int axis = 0; axis < 3; axis++) {
                            min[axis] = Math.min(min[axis], corners[i][axis]);
                            max[axis] = Math.max(max[axis], corners[i][axis]);
                        }
                    }
                }
                quads.add(corners);
            }
            return new Shape(quads, min[0], max[0], min[1], max[1], min[2], max[2]);
        });
    }

    /** Draws the part of the item between two heights. */
    private static void slice(PoseStack poses, VertexConsumer buffer, Shape shape, float from, float to, int r, int g,
                              int b, int a, int light) {
        for (float[][] quad : shape.quads) {
            List<float[]> polygon = clip(clip(List.of(quad), from, 1), to, -1);
            for (int i = 1; i + 1 < polygon.size(); i += 2) {
                float[] last = polygon.get(Math.min(i + 2, polygon.size() - 1));
                for (float[] v : new float[][]{polygon.get(0), polygon.get(i), polygon.get(i + 1), last}) {
                    vertex(poses, buffer, v[0], v[1], v[2], v[3], v[4], r, g, b, a, light, 0, 1, 0);
                }
            }
        }
    }

    /** Keeps what is above (sign 1) or below (sign -1) the height. */
    private static List<float[]> clip(List<float[]> in, float height, int sign) {
        List<float[]> out = new ArrayList<>(6);
        for (int i = 0; i < in.size(); i++) {
            float[] a = in.get(i), b = in.get((i + 1) % in.size());
            float da = (a[1] - height) * sign, db = (b[1] - height) * sign;
            if (da >= 0) {
                out.add(a);
            }
            if (da >= 0 != db >= 0) {
                float t = da / (da - db);
                float[] v = new float[5];
                for (int k = 0; k < 5; k++) {
                    v[k] = a[k] + (b[k] - a[k]) * t;
                }
                out.add(v);
            }
        }
        return out;
    }

    private static void vertex(PoseStack poses, VertexConsumer buffer, float x, float y, float z, float u, float v,
                               int r, int g, int b, int a, int light, float nx, float ny, float nz) {
        buffer.addVertex(poses.last().pose(), x, y, z).setColor(r, g, b, a).setUv(u, v)
                .setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(poses.last(), nx, ny, nz);
    }

    /** The six faces of a box as corner indices; bit 0 = max x, bit 1 = max y, bit 2 = max z. */
    private static final int[][] FACES = {{0, 1, 5, 4}, {2, 6, 7, 3}, {0, 2, 3, 1}, {4, 5, 7, 6}, {0, 4, 6, 2},
            {1, 3, 7, 5}};
    private static final int[][] NORMALS = {{0, -1, 0}, {0, 1, 0}, {0, 0, -1}, {0, 0, 1}, {-1, 0, 0}, {1, 0, 0}};

    /** A solid box textured with one 16x16 tile of the parts texture. */
    private static void box(PoseStack poses, VertexConsumer buffer, float x0, float y0, float z0, float x1, float y1,
                            float z1, int u, int v, int light) {
        for (int f = 0; f < 6; f++) {
            int[] n = NORMALS[f];
            for (int i = 0; i < 4; i++) {
                int c = FACES[f][i];
                vertex(poses, buffer, (c & 1) != 0 ? x1 : x0, (c & 2) != 0 ? y1 : y0, (c & 4) != 0 ? z1 : z0,
                        (u + (i == 1 || i == 2 ? 16 : 0)) / 32F, (v + (i >= 2 ? 16 : 0)) / 48F,
                        255, 255, 255, 255, light, n[0], n[1], n[2]);
            }
        }
    }

    private static void cube(PoseStack poses, VertexConsumer buffer, float x0, float y0, float z0, float x1, float y1,
                             float z1, int r, int g, int b, int a) {
        for (int[] face : FACES) {
            for (int c : face) {
                buffer.addVertex(poses.last().pose(), (c & 1) != 0 ? x1 : x0, (c & 2) != 0 ? y1 : y0,
                        (c & 4) != 0 ? z1 : z0).setColor(r, g, b, a);
            }
        }
    }

    private static void beam(PoseStack poses, VertexConsumer buffer, float x, float z, float y0, float y1,
                             float radius, int r, int g, int b, int a) {
        cube(poses, buffer, x - radius, y0, z - radius, x + radius, y1, z + radius, r, g, b, a);
    }
}
