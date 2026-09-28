// Ported from Supplementaries 3.9.9 net/mehvahdjukaar/supplementaries/client/particles/WindSwirlParticle.java (Supplementaries Team License 1.5; redistribution permitted by the owner, see README credits).
package com.temog.contraband.client.breezerod;

import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Camera;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleProvider;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.client.particle.TextureSheetParticle;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

// A wind streak spiralling up the 4 sides of an open ended box, like a tiny tornado hugging a rod.
public class WindSwirlParticle extends TextureSheetParticle {

    private static final float WIDTH = 4 / 16f;
    private static final float BOX_HEIGHT = 3 / 16f;
    private static final float STREAK_THICKNESS = 1 / 16f;
    private static final float STREAK_LENGTH = 0.5f;
    private static final float LAPS = 1.35f;

    private final Vector3f axisDir;
    private final Vector3f[] sideNormals;
    private final float startOffset;

    private WindSwirlParticle(ClientLevel level, double x, double y, double z, Direction.Axis rodAxis, SpriteSet sprites) {
        super(level, x, y, z);
        this.pickSprite(sprites);

        Vector3f right;
        Vector3f forward;
        switch (rodAxis) {
            case X -> {
                this.axisDir = new Vector3f(1, 0, 0);
                right = new Vector3f(0, 1, 0);
                forward = new Vector3f(0, 0, 1);
            }
            case Z -> {
                this.axisDir = new Vector3f(0, 0, 1);
                right = new Vector3f(1, 0, 0);
                forward = new Vector3f(0, 1, 0);
            }
            default -> {
                this.axisDir = new Vector3f(0, 1, 0);
                right = new Vector3f(1, 0, 0);
                forward = new Vector3f(0, 0, 1);
            }
        }
        if (this.random.nextBoolean()) {
            Vector3f swap = right;
            right = forward;
            forward = swap;
        }
        // CHANGED: new Vector3f(v).negate() instead of v.mul(-1, new Vector3f())
        this.sideNormals = new Vector3f[]{new Vector3f(forward).negate(), right, forward, new Vector3f(right).negate()};

        this.startOffset = this.random.nextFloat();
        this.lifetime = 18 + this.random.nextInt(13);
        this.gravity = 0;
        this.friction = 1;
        this.hasPhysics = false;
        this.setSize(0.01f, 0.01f);

        float drift = 0.002f + this.random.nextFloat() * 0.004f;
        this.xd = this.axisDir.x() * drift;
        this.yd = this.axisDir.y() * drift;
        this.zd = this.axisDir.z() * drift;
    }

    @Override
    public ParticleRenderType getRenderType() {
        return ParticleRenderType.PARTICLE_SHEET_TRANSLUCENT;
    }

    private static float fadeEnvelope(float progress) {
        float in = Mth.clamp(progress / 0.25f, 0, 1);
        float out = Mth.clamp((1 - progress) / 0.4f, 0, 1);
        return in * out;
    }

    @Override
    public void render(VertexConsumer buffer, Camera camera, float partialTicks) {
        float progress = Mth.clamp((this.age + partialTicks) / this.lifetime, 0, 1);
        float a = this.alpha * fadeEnvelope(progress);
        if (a <= 0.005f) return;

        Vec3 camPos = camera.getPosition();
        float cx = (float) (Mth.lerp(partialTicks, this.xo, this.x) - camPos.x);
        float cy = (float) (Mth.lerp(partialTicks, this.yo, this.y) - camPos.y);
        float cz = (float) (Mth.lerp(partialTicks, this.zo, this.z) - camPos.z);

        float head = this.startOffset + progress * LAPS;
        float tail = head - STREAK_LENGTH;
        float wrap = Mth.floor(tail);
        tail -= wrap;
        head -= wrap;

        float climb = (progress - 0.5f) * (BOX_HEIGHT - STREAK_THICKNESS);

        int light = this.getLightColor(partialTicks); // CHANGED: packed int, no VertexUtil.lightU/lightV, no PoseStack

        for (int side = 0; side < 4; side++) {
            for (int lap = 0; lap < 2; lap++) {
                float sideStart = side * 0.25f + lap;
                float from = Math.max(tail, sideStart);
                float to = Math.min(head, sideStart + 0.25f);
                if (to <= from) continue;
                drawSegment(buffer, side,
                        (from - sideStart) * 4, (to - sideStart) * 4,
                        (from - tail) / STREAK_LENGTH, (to - tail) / STREAK_LENGTH,
                        climb, cx, cy, cz, a, light);
            }
        }
    }

    private void drawSegment(VertexConsumer buffer, int side, float from, float to, float u0, float u1, float climb,
                             float cx, float cy, float cz, float a, int light) {
        Vector3f normal = this.sideNormals[side];
        Vector3f tangent = this.sideNormals[(side + 1) & 3];

        // CHANGED: 1.20.1 getU/getV take 0..16 (TextureAtlasSprite.java:66-68,84-86); u0/u1 here are 0..1 fractions.
        float su0 = Mth.lerp(u0, this.sprite.getU0(), this.sprite.getU1());
        float su1 = Mth.lerp(u1, this.sprite.getU0(), this.sprite.getU1());
        float sv0 = this.sprite.getV0();
        float sv1 = this.sprite.getV1();
        float top = climb + STREAK_THICKNESS / 2;
        float bottom = climb - STREAK_THICKNESS / 2;

        // both windings so the far sides of the ring show up too
        vertex(buffer, normal, tangent, from, top, su0, sv0, cx, cy, cz, a, light);
        vertex(buffer, normal, tangent, to, top, su1, sv0, cx, cy, cz, a, light);
        vertex(buffer, normal, tangent, to, bottom, su1, sv1, cx, cy, cz, a, light);
        vertex(buffer, normal, tangent, from, bottom, su0, sv1, cx, cy, cz, a, light);

        vertex(buffer, normal, tangent, from, bottom, su0, sv1, cx, cy, cz, a, light);
        vertex(buffer, normal, tangent, to, bottom, su1, sv1, cx, cy, cz, a, light);
        vertex(buffer, normal, tangent, to, top, su1, sv0, cx, cy, cz, a, light);
        vertex(buffer, normal, tangent, from, top, su0, sv0, cx, cy, cz, a, light);
    }

    private void vertex(VertexConsumer buffer, Vector3f normal, Vector3f tangent,
                        float alongSide, float alongAxis, float u, float v,
                        float cx, float cy, float cz, float a, int light) {
        float outwards = WIDTH / 2;
        float sideways = (alongSide - 0.5f) * WIDTH;
        float px = cx + normal.x() * outwards + tangent.x() * sideways + this.axisDir.x() * alongAxis;
        float py = cy + normal.y() * outwards + tangent.y() * sideways + this.axisDir.y() * alongAxis;
        float pz = cz + normal.z() * outwards + tangent.z() * sideways + this.axisDir.z() * alongAxis;
        // CHANGED: DefaultVertexFormat.PARTICLE order (Position, UV0, Color, UV2), terminated by endVertex().
        // Moonlight 1.20 VertexUtil.vert writes block order and makes BufferBuilder.endVertex throw.
        buffer.vertex(px, py, pz).uv(u, v).color(this.rCol, this.gCol, this.bCol, a).uv2(light).endVertex();
    }

    public static class Factory implements ParticleProvider<SimpleParticleType> {
        private final SpriteSet sprites;

        public Factory(SpriteSet spriteSet) {
            this.sprites = spriteSet;
        }

        @Override
        public Particle createParticle(SimpleParticleType type, ClientLevel level, double x, double y, double z,
                                       double axisOrdinal, double unusedY, double unusedZ) {
            Direction.Axis[] axes = Direction.Axis.values();
            // CHANGED: clamp; /particle with count > 0 sends random (possibly negative) speeds
            int i = Mth.clamp((int) axisOrdinal, 0, axes.length - 1);
            return new WindSwirlParticle(level, x, y, z, axes[i], this.sprites);
        }
    }
}
