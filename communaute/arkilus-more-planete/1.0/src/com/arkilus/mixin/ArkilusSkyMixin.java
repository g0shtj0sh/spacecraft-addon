package com.arkilus.mixin;

import com.mojang.blaze3d.PrimitiveTopology;
import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.textures.GpuSampler;
import com.mojang.blaze3d.textures.GpuTextureView;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.spacecraft.client.render.space.SpaceSkyState;
import com.spacecraft.space.earth.EarthFace;
import com.spacecraft.space.earth.EarthLayout;
import com.spacecraft.space.earth.EarthLight;
import com.spacecraft.space.earth.EarthMapping;
import com.spacecraft.space.solar.SunDirection;
import java.lang.reflect.Constructor;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.DynamicUniforms;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Matrix4fStack;
import org.joml.Vector3f;
import org.joml.Vector4f;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Ajoute Arkilus, une planète cubique, au ciel de l'espace de SpaceCraft. */
@Mixin(targets = "com.spacecraft.client.render.space.SpaceSkyRenderer", remap = false)
public abstract class ArkilusSkyMixin {
    @Shadow @Final private static List<Object> DRAWS;
    @Shadow @Final private static List<Object> TRANSFORMS;
    @Shadow private static GpuBuffer earthCube;
    @Shadow private static GpuBuffer cloudCube;
    @Shadow private static GpuBuffer atmosphereCubes;

    // Position (en blocs) et taille d'Arkilus. La Terre est en -2048, -512, -2048 (demi-côté 1024).
    private static final double X = 6952.0, Y = 88.0, Z = -8048.0, HALF = 900.0;
    private static final int CELLS = 16;

    private static GpuBuffer arkilus$cube;
    private static float arkilus$litAngle;
    private static Constructor<?> arkilus$draw;

    @Inject(method = "render", remap = false, at = @At(value = "INVOKE", remap = false,
            target = "Lcom/spacecraft/client/render/space/SpaceSkyRenderer;collectDepthMask(Lcom/spacecraft/space/earth/EarthLayout;I)V"))
    private static void arkilus$collect(CallbackInfo info) {
        EarthLayout layout = new EarthLayout(X, Y, Z, HALF, 8.0, 0.0, 0.0);
        EarthMapping.Imposter planet = EarthMapping.imposter(layout, SpaceSkyState.slice(),
                SpaceSkyState.cameraX(), SpaceSkyState.cameraY(), SpaceSkyState.cameraZ(),
                SpaceSkyState.depthFar());
        if (planet == null) {
            return;
        }
        arkilus$buildCube(SpaceSkyState.sunAngle());

        Matrix4fStack stack = RenderSystem.getModelViewStack();
        stack.pushMatrix();
        stack.translate((float) planet.offsetX(), (float) planet.offsetY(), (float) planet.offsetZ());
        stack.scale((float) planet.halfSize());
        TRANSFORMS.add(new DynamicUniforms.Transform(new Matrix4f(stack),
                new Vector4f(1.0f, 1.0f, 1.0f, 1.0f), new Vector3f(), new Matrix4f()));
        stack.popMatrix();

        GpuTextureView view = Minecraft.getInstance().getTextureManager()
                .getTexture(Identifier.fromNamespaceAndPath("arkilus", "textures/environment/arkilus.png"))
                .getTextureView();
        GpuSampler sampler = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR);
        Object draw = arkilus$newDraw(RenderPipelines.END_SKY, view, sampler,
                arkilus$cube, TRANSFORMS.size() - 1, 6 * CELLS * CELLS * 6);

        // La planète la plus lointaine doit être dessinée avant l'autre.
        int first = -1;
        int last = -1;
        for (int i = 0; i < DRAWS.size(); i++) {
            Object buffer = arkilus$verticesOf(DRAWS.get(i));
            if (buffer != null && (buffer == earthCube || buffer == cloudCube || buffer == atmosphereCubes)) {
                if (first < 0) {
                    first = i;
                }
                last = i;
            }
        }
        if (first < 0) {
            DRAWS.add(draw);
            return;
        }
        EarthLayout earth = com.spacecraft.client.space.ClientEarth.layout();
        DRAWS.add(arkilus$distance(layout) > arkilus$distance(earth) ? first : last + 1, draw);
    }

    private static double arkilus$distance(EarthLayout layout) {
        double dx = layout.centerX() - SpaceSkyState.cameraX();
        double dy = layout.centerY() - com.spacecraft.space.slice.SpaceSlices.toGlobalY(
                SpaceSkyState.slice(), SpaceSkyState.cameraY());
        double dz = layout.centerZ() - SpaceSkyState.cameraZ();
        return dx * dx + dy * dy + dz * dz;
    }

    private static Object arkilus$newDraw(RenderPipeline pipeline, GpuTextureView view, GpuSampler sampler,
            GpuBuffer vertices, int transform, int indices) {
        try {
            if (arkilus$draw == null) {
                arkilus$draw = Class.forName("com.spacecraft.client.render.space.SpaceSkyRenderer$Draw")
                        .getDeclaredConstructors()[0];
                arkilus$draw.setAccessible(true);
            }
            return arkilus$draw.newInstance(pipeline, view, sampler, vertices, transform, 0, indices);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Arkilus : version de SpaceCraft incompatible", e);
        }
    }

    private static Object arkilus$verticesOf(Object draw) {
        try {
            java.lang.reflect.Field field = draw.getClass().getDeclaredField("vertices");
            field.setAccessible(true);
            return field.get(draw);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Arkilus : version de SpaceCraft incompatible", e);
        }
    }

    /** Construit le cube, et le ré-éclaire quand le Soleil a bougé. */
    private static void arkilus$buildCube(float sunAngle) {
        if (arkilus$cube != null && Math.abs(sunAngle - arkilus$litAngle) < 0.01f) {
            return;
        }
        Vec3 sun = SunDirection.ofAngle(sunAngle * 57.295776f);
        VertexFormat format = DefaultVertexFormat.POSITION_TEX_COLOR;
        try (ByteBufferBuilder bytes = ByteBufferBuilder.exactlySized(
                6 * CELLS * CELLS * 4 * format.getVertexSize())) {
            BufferBuilder builder = new BufferBuilder(bytes, PrimitiveTopology.QUADS, format);
            for (EarthFace face : EarthFace.values()) {
                for (int y = 0; y < CELLS; y++) {
                    for (int x = 0; x < CELLS; x++) {
                        for (int corner = 0; corner < 4; corner++) {
                            int i = x + (EarthFace.cornerA(corner) + 1) / 2;
                            int j = y + (EarthFace.cornerB(corner) + 1) / 2;
                            float u = (float) i / CELLS;
                            float v = (float) j / CELLS;
                            Vector3f point = face.point(2.0f * u - 1.0f, 2.0f * v - 1.0f);
                            float facing = EarthLight.facing(point.x, point.y, point.z, sun);
                            float light = Math.max(0.0f, Math.min(1.0f, (facing + 0.2f) / 0.8f));
                            int grey = (int) (255.0f * (0.06f + 0.94f * light * light * (3.0f - 2.0f * light)));
                            // Atlas 3 x 2 ; un demi-pixel de marge évite les coutures.
                            float inU = 0.001f + u * 0.998f;
                            float inV = 0.001f + v * 0.998f;
                            builder.addVertex(point.x, point.y, point.z)
                                    .setUv((face.ordinal() % 3 + inU) / 3.0f, (face.ordinal() / 3 + inV) / 2.0f)
                                    .setColor(0xFF000000 | grey << 16 | grey << 8 | grey);
                        }
                    }
                }
            }
            try (MeshData mesh = builder.buildOrThrow()) {
                if (arkilus$cube == null) {
                    arkilus$cube = RenderSystem.getDevice()
                            .createBuffer(() -> "Arkilus", 40, mesh.vertexBuffer());
                } else {
                    RenderSystem.getDevice().createCommandEncoder()
                            .writeToBuffer(arkilus$cube.slice(), mesh.vertexBuffer());
                }
            }
        }
        arkilus$litAngle = sunAngle;
    }
}
