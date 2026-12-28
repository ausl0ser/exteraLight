package com.exteragram.messenger.exteralight;

import android.annotation.SuppressLint;
import android.graphics.Matrix;
import android.graphics.Path;

import androidx.graphics.shapes.Morph;
import androidx.graphics.shapes.MutableCubic;
import androidx.graphics.shapes.RoundedPolygon;
import androidx.graphics.shapes.Shapes_androidKt;

import com.google.android.material.shape.MaterialShapes;

import kotlin.Unit;
import kotlin.jvm.functions.Function1;

/**
 * Shared, thread-safe geometry and morphing helper built on official
 * Material 3 Expressive {@link MaterialShapes} and {@code androidx.graphics.shapes}.
 * <p>
 * All unit polygons are strictly normalized by their exact Bezier bounds into the
 * centered {@code [-1..1]} box so asymmetric shapes ({@code HEART}, {@code ARCH},
 * {@code GHOSTISH}, odd-lobed cookies) stay centered without clipping during scaling or morphing.
 */
@SuppressLint("RestrictedApi")
public final class Md3MorphMath {

    public static final int SHAPE_CIRCLE = 0;
    public static final int SHAPE_SQUIRCLE = 1;
    public static final int SHAPE_COOKIE_10 = 2;
    public static final int SHAPE_BURST_8 = 3;
    public static final int SHAPE_BURST = SHAPE_BURST_8;
    public static final int SHAPE_CLOVER_4 = 4;
    public static final int SHAPE_CLOVER = SHAPE_CLOVER_4;
    public static final int SHAPE_FLOWER_6 = 5;
    public static final int SHAPE_FLOWER = SHAPE_FLOWER_6;

    public static final int SHAPE_COOKIE_4 = 6;
    public static final int SHAPE_COOKIE_6 = 7;
    public static final int SHAPE_COOKIE_7 = 8;
    public static final int SHAPE_COOKIE_12 = 9;
    public static final int SHAPE_CLOVER_8 = 10;
    public static final int SHAPE_SUNNY = 11;
    public static final int SHAPE_VERY_SUNNY = 12;
    public static final int SHAPE_PUFFY_DIAMOND = 13;
    public static final int SHAPE_PIXEL_CIRCLE = 14;
    public static final int SHAPE_DIAMOND = 15;
    public static final int SHAPE_GEM = 16;
    public static final int SHAPE_PENTAGON = 17;
    public static final int SHAPE_SLANTED_SQUARE = 18;
    public static final int SHAPE_ARCH = 19;
    public static final int SHAPE_GHOSTISH = 20;
    public static final int SHAPE_HEART = 21;

    public static final int SHAPE_COUNT = 22;

    // Kept for legacy callers (copyShapeRadii / interpolateRadii / buildPathFromRadii).
    public static final int SAMPLES = 120;

    private static final int SHARED_AVATAR_CACHE_SIZE = 32;

    private static final RoundedPolygon[] UNIT_POLYGONS = new RoundedPolygon[SHAPE_COUNT];
    private static final Morph[][] MORPHS = new Morph[SHAPE_COUNT][SHAPE_COUNT];

    private static final ThreadLocal<Matrix> SCRATCH_MATRIX = ThreadLocal.withInitial(Matrix::new);
    private static final ThreadLocal<CubicPathEmitter> CUBIC_EMITTER = ThreadLocal.withInitial(CubicPathEmitter::new);
    private static final ThreadLocal<ThreadPathState> THREAD_PATHS = ThreadLocal.withInitial(ThreadPathState::new);

    private static final class SharedPathEntry {
        int shape = -1;
        int quarterPxRadius = -1;
        int lastUsedTick = 0;
        Path path;
    }

    private static final class ThreadPathState {
        final Path[] unitPaths = new Path[SHAPE_COUNT];
        final SharedPathEntry[] avatarCache = new SharedPathEntry[SHARED_AVATAR_CACHE_SIZE];
        int cacheTick = 0;

        Path getUnitPath(int shape) {
            Path p = unitPaths[shape];
            if (p == null) {
                p = new Path();
                if (shape == SHAPE_CIRCLE) {
                    p.addCircle(0f, 0f, 1f, Path.Direction.CW);
                } else {
                    Shapes_androidKt.toPath(getUnitPolygon(shape), p);
                }
                unitPaths[shape] = p;
            }
            return p;
        }
    }

    private static final class CubicPathEmitter implements Function1<MutableCubic, Unit> {
        final MutableCubic cubic = new MutableCubic();
        Path path;
        boolean first;
        float cx;
        float cy;
        float scaleCos;
        float scaleSin;

        void begin(Path path, float cx, float cy, float radius, float rotationDeg) {
            this.path = path;
            this.cx = cx;
            this.cy = cy;
            if (Math.abs(rotationDeg) > 1e-4f) {
                double rad = Math.toRadians(rotationDeg);
                this.scaleCos = radius * (float) Math.cos(rad);
                this.scaleSin = radius * (float) Math.sin(rad);
            } else {
                this.scaleCos = radius;
                this.scaleSin = 0f;
            }
            this.first = true;
            path.rewind();
        }

        @Override
        public Unit invoke(MutableCubic c) {
            float a0x = c.getAnchor0X();
            float a0y = c.getAnchor0Y();
            if (first) {
                path.moveTo(
                        cx + a0x * scaleCos - a0y * scaleSin,
                        cy + a0x * scaleSin + a0y * scaleCos
                );
                first = false;
            }
            float c0x = c.getControl0X();
            float c0y = c.getControl0Y();
            float c1x = c.getControl1X();
            float c1y = c.getControl1Y();
            float a1x = c.getAnchor1X();
            float a1y = c.getAnchor1Y();
            path.cubicTo(
                    cx + c0x * scaleCos - c0y * scaleSin,
                    cy + c0x * scaleSin + c0y * scaleCos,
                    cx + c1x * scaleCos - c1y * scaleSin,
                    cy + c1x * scaleSin + c1y * scaleCos,
                    cx + a1x * scaleCos - a1y * scaleSin,
                    cy + a1x * scaleSin + a1y * scaleCos
            );
            return Unit.INSTANCE;
        }
    }

    private static RoundedPolygon getUnitPolygon(int shape) {
        int idx = clampShape(shape);
        RoundedPolygon p = UNIT_POLYGONS[idx];
        if (p != null) {
            return p;
        }
        synchronized (UNIT_POLYGONS) {
            p = UNIT_POLYGONS[idx];
            if (p != null) {
                return p;
            }
            p = toUnitCenteredPolygon(rawMaterialShape(idx));
            UNIT_POLYGONS[idx] = p;
            return p;
        }
    }

    private static RoundedPolygon rawMaterialShape(int shape) {
        switch (shape) {
            case SHAPE_SQUIRCLE: return MaterialShapes.SQUARE;
            case SHAPE_COOKIE_10: return MaterialShapes.COOKIE_9;
            case SHAPE_BURST_8: return MaterialShapes.SOFT_BURST;
            case SHAPE_CLOVER_4: return MaterialShapes.CLOVER_4;
            case SHAPE_FLOWER_6: return MaterialShapes.FLOWER;
            case SHAPE_COOKIE_4: return MaterialShapes.COOKIE_4;
            case SHAPE_COOKIE_6: return MaterialShapes.COOKIE_6;
            case SHAPE_COOKIE_7: return MaterialShapes.COOKIE_7;
            case SHAPE_COOKIE_12: return MaterialShapes.COOKIE_12;
            case SHAPE_CLOVER_8: return MaterialShapes.CLOVER_8;
            case SHAPE_SUNNY: return MaterialShapes.SUNNY;
            case SHAPE_VERY_SUNNY: return MaterialShapes.VERY_SUNNY;
            case SHAPE_PUFFY_DIAMOND: return MaterialShapes.PUFFY_DIAMOND;
            case SHAPE_PIXEL_CIRCLE: return MaterialShapes.PIXEL_CIRCLE;
            case SHAPE_DIAMOND: return MaterialShapes.DIAMOND;
            case SHAPE_GEM: return MaterialShapes.GEM;
            case SHAPE_PENTAGON: return MaterialShapes.PENTAGON;
            case SHAPE_SLANTED_SQUARE: return MaterialShapes.SLANTED_SQUARE;
            case SHAPE_ARCH: return MaterialShapes.ARCH;
            case SHAPE_GHOSTISH: return MaterialShapes.GHOSTISH;
            case SHAPE_HEART: return MaterialShapes.HEART;
            case SHAPE_CIRCLE:
            default:
                return MaterialShapes.CIRCLE;
        }
    }

    private Md3MorphMath() {
    }

    private static RoundedPolygon toUnitCenteredPolygon(RoundedPolygon raw) {
        float[] b = new float[4];
        raw.calculateBounds(b, false);
        float cx = (b[0] + b[2]) * 0.5f;
        float cy = (b[1] + b[3]) * 0.5f;
        float span = Math.max(b[2] - b[0], b[3] - b[1]);
        float scale = span > 1e-4f ? 2f / span : 1f;
        Matrix m = new Matrix();
        m.setTranslate(-cx, -cy);
        m.postScale(scale, scale);
        return Shapes_androidKt.transformed(raw, m);
    }

    private static Morph getOrCreateMorph(int fromShape, int toShape) {
        synchronized (MORPHS) {
            Morph m = MORPHS[fromShape][toShape];
            if (m == null) {
                m = new Morph(getUnitPolygon(fromShape), getUnitPolygon(toShape));
                MORPHS[fromShape][toShape] = m;
            }
            return m;
        }
    }

    public static int clampShape(int shape) {
        return Math.max(0, Math.min(SHAPE_COUNT - 1, shape));
    }

    public static int avatarModeToShape(int avatarShapeMode) {
        return clampShape(avatarShapeMode);
    }

    /**
     * Returns a shared read-only {@link Path} centered at (0, 0) for the given avatar shape mode and radius.
     * Callers must draw it via {@code canvas.save(); canvas.translate(cx, cy); canvas.drawPath(...); canvas.restore();}
     * and MUST NOT mutate the returned {@link Path}.
     */
    public static Path getSharedCenteredAvatarPath(int avatarShapeMode, float radius) {
        return getSharedCenteredShapePath(avatarModeToShape(avatarShapeMode), radius);
    }

    /**
     * Returns a shared read-only {@link Path} centered at (0, 0) for the given {@code SHAPE_*} constant and radius.
     * Quantized to 0.25px steps so Skia keeps GPU path atlas entries warm without jitter on fractional radii.
     */
    public static Path getSharedCenteredShapePath(int mathShape, float radius) {
        int shape = clampShape(mathShape);
        int quarterPx = Math.max(1, Math.round(radius * 4f));
        float quantizedRadius = quarterPx * 0.25f;

        ThreadPathState state = THREAD_PATHS.get();
        int lruIdx = 0;
        int minTick = Integer.MAX_VALUE;
        for (int i = 0; i < SHARED_AVATAR_CACHE_SIZE; i++) {
            SharedPathEntry entry = state.avatarCache[i];
            if (entry == null) {
                lruIdx = i;
                break;
            }
            if (entry.shape == shape && entry.quarterPxRadius == quarterPx && entry.path != null) {
                entry.lastUsedTick = ++state.cacheTick;
                return entry.path;
            }
            if (entry.lastUsedTick < minTick) {
                minTick = entry.lastUsedTick;
                lruIdx = i;
            }
        }

        // Allocate a fresh Path on cache miss/eviction so any in-flight GPU/canvas reference stays intact.
        Path newPath = new Path();
        transformUnitShape(newPath, shape, 0f, 0f, quantizedRadius, 0f);
        SharedPathEntry slot = new SharedPathEntry();
        slot.shape = shape;
        slot.quarterPxRadius = quarterPx;
        slot.lastUsedTick = ++state.cacheTick;
        slot.path = newPath;
        state.avatarCache[lruIdx] = slot;
        return newPath;
    }

    public static void buildAvatarShapePath(Path out, float cx, float cy, float radius, int avatarShapeMode) {
        if (out == null || radius <= 0f) {
            return;
        }
        transformUnitShape(out, avatarModeToShape(avatarShapeMode), cx, cy, radius, 0f);
    }

    private static void transformUnitShape(Path out, int shape, float cx, float cy, float radius, float rotationDeg) {
        Matrix m = SCRATCH_MATRIX.get();
        m.reset();
        m.setScale(radius, radius);
        if (Math.abs(rotationDeg) > 1e-4f) {
            m.postRotate(rotationDeg);
        }
        if (cx != 0f || cy != 0f) {
            m.postTranslate(cx, cy);
        }
        THREAD_PATHS.get().getUnitPath(clampShape(shape)).transform(m, out);
    }

    public static void buildMorphedPath(
            Path out,
            float cx,
            float cy,
            float radius,
            int fromShape,
            int toShape,
            float t,
            float rotationDeg
    ) {
        if (out == null || radius <= 0f) {
            return;
        }
        int clampedFrom = clampShape(fromShape);
        int clampedTo = clampShape(toShape);
        if (clampedFrom == clampedTo) {
            transformUnitShape(out, clampedTo, cx, cy, radius, rotationDeg);
            return;
        }
        if (t <= 1e-3f) {
            transformUnitShape(out, clampedFrom, cx, cy, radius, rotationDeg);
            return;
        }
        if (t >= 1f - 1e-3f) {
            transformUnitShape(out, clampedTo, cx, cy, radius, rotationDeg);
            return;
        }

        float clampedT = Math.max(0f, Math.min(1f, t));
        Morph morph = getOrCreateMorph(clampedFrom, clampedTo);
        CubicPathEmitter emitter = CUBIC_EMITTER.get();
        emitter.begin(out, cx, cy, radius, rotationDeg);
        morph.forEachCubic(clampedT, emitter.cubic, emitter);
        if (!emitter.first) {
            out.close();
        }
        emitter.path = null;
    }

    public static void copyShapeRadii(int shape, float[] dst) {
        if (dst == null || dst.length < SAMPLES) {
            return;
        }
        float[] legacy = LegacyPolarFallback.getTable(clampShape(shape));
        System.arraycopy(legacy, 0, dst, 0, SAMPLES);
    }

    public static void interpolateRadii(float[] from, float[] to, float t, float[] dst) {
        if (from == null || to == null || dst == null || dst.length < SAMPLES) {
            return;
        }
        float clampedT = Math.max(0f, Math.min(1f, t));
        for (int i = 0; i < SAMPLES; i++) {
            float r = from[i] + (to[i] - from[i]) * clampedT;
            dst[i] = Math.max(0.45f, Math.min(1.18f, r));
        }
    }

    public static void buildPathFromRadii(
            Path out,
            float cx,
            float cy,
            float radius,
            float[] radii,
            float rotationDeg
    ) {
        if (out == null || radius <= 0f || radii == null || radii.length < SAMPLES) {
            return;
        }
        LegacyPolarFallback.emitFromRadii(out, cx, cy, radius, radii, rotationDeg);
    }

    /**
     * Lazy legacy polar helper only allocated if deprecated radii-array APIs are invoked externally.
     */
    private static final class LegacyPolarFallback {
        private static final float[][] TABLES = new float[SHAPE_COUNT][SAMPLES];
        private static final float[] COS = new float[SAMPLES];
        private static final float[] SIN = new float[SAMPLES];

        static {
            for (int i = 0; i < SAMPLES; i++) {
                double theta = 2.0 * Math.PI * i / SAMPLES;
                COS[i] = (float) Math.cos(theta);
                SIN[i] = (float) Math.sin(theta);
                TABLES[SHAPE_CIRCLE][i] = 1.0f;
                double absC = Math.pow(Math.abs(COS[i]), 4.2);
                double absS = Math.pow(Math.abs(SIN[i]), 4.2);
                float sq = (float) (1.0 / Math.pow(absC + absS, 1.0 / 4.2));
                float squircle = Math.max(0.72f, Math.min(1.0f, sq * 0.94f));
                TABLES[SHAPE_SQUIRCLE][i] = squircle;
                TABLES[SHAPE_COOKIE_10][i] = (float) (0.915 + 0.085 * Math.cos(9.0 * theta));
                TABLES[SHAPE_BURST_8][i] = (float) (0.87 + 0.13 * Math.cos(10.0 * theta));
                TABLES[SHAPE_CLOVER_4][i] = (float) (0.86 + 0.14 * Math.cos(4.0 * theta));
                TABLES[SHAPE_FLOWER_6][i] = (float) (0.89 + 0.11 * Math.cos(8.0 * theta));
                TABLES[SHAPE_COOKIE_4][i] = (float) (0.90 + 0.10 * Math.cos(4.0 * theta));
                TABLES[SHAPE_COOKIE_6][i] = (float) (0.905 + 0.095 * Math.cos(6.0 * theta));
                TABLES[SHAPE_COOKIE_7][i] = (float) (0.91 + 0.09 * Math.cos(7.0 * theta));
                TABLES[SHAPE_COOKIE_12][i] = (float) (0.925 + 0.075 * Math.cos(12.0 * theta));
                TABLES[SHAPE_CLOVER_8][i] = (float) (0.875 + 0.125 * Math.cos(8.0 * theta));
                TABLES[SHAPE_SUNNY][i] = (float) (0.88 + 0.12 * Math.cos(8.0 * theta));
                TABLES[SHAPE_VERY_SUNNY][i] = (float) (0.86 + 0.14 * Math.cos(10.0 * theta));
                TABLES[SHAPE_PUFFY_DIAMOND][i] = (float) (0.85 + 0.15 * Math.cos(4.0 * theta));
                TABLES[SHAPE_PIXEL_CIRCLE][i] = squircle;
                TABLES[SHAPE_DIAMOND][i] = (float) (0.82 + 0.18 * Math.cos(4.0 * theta));
                TABLES[SHAPE_GEM][i] = (float) (0.87 + 0.13 * Math.cos(6.0 * theta));
                TABLES[SHAPE_PENTAGON][i] = (float) (0.88 + 0.12 * Math.cos(5.0 * theta));
                TABLES[SHAPE_SLANTED_SQUARE][i] = squircle;
                TABLES[SHAPE_ARCH][i] = squircle;
                TABLES[SHAPE_GHOSTISH][i] = squircle;
                TABLES[SHAPE_HEART][i] = (float) (0.86 + 0.14 * Math.sin(theta));
            }
        }

        static float[] getTable(int s) {
            return TABLES[s];
        }

        static void emitFromRadii(Path out, float cx, float cy, float radius, float[] radii, float rotDeg) {
            out.rewind();
            double radRot = Math.toRadians(rotDeg);
            float cosR = (float) Math.cos(radRot);
            float sinR = (float) Math.sin(radRot);
            for (int i = 0; i < SAMPLES; i++) {
                float r = radius * Math.max(0.45f, Math.min(1.18f, radii[i]));
                float x0 = r * COS[i];
                float y0 = r * SIN[i];
                float x = cx + x0 * cosR - y0 * sinR;
                float y = cy + x0 * sinR + y0 * cosR;
                if (i == 0) out.moveTo(x, y);
                else out.lineTo(x, y);
            }
            out.close();
        }
    }
}
