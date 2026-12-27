package be.sm08p.ledbridge;

import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.graphics.Typeface;

/**
 * Draws the main picture: a house on a tablet, wired to one hexagon per colour.
 * Positions are in units, where the scene is about 110 wide and 100 high around its centre.
 */
final class HubPainter {
    /** Null is the Off button. */
    static final LedColor[] NODES = {
            LedColor.RED, LedColor.YELLOW, LedColor.GREEN, LedColor.CYAN,
            LedColor.BLUE, LedColor.MAGENTA, LedColor.WHITE, null
    };
    static final float NODE_RADIUS = 9.5f;

    private static final float[][] POSITIONS = {
            {-43, 19}, {-43, -7}, {-31, -30}, {-11, -40},
            {11, -40}, {31, -30}, {43, -7}, {43, 19}
    };
    /** Each wire runs from its hexagon to the house, as x, y pairs. */
    private static final float[][] WIRES = {
            {-34.8f, 19, -28, 19, -28, 27, -19, 27},
            {-34.8f, -7, -28, -7, -28, 13, -19, 13},
            {-31, -20.5f, -31, -13, -21, -13, -21, 2, -13, 2},
            {-11, -30.5f, -11, -22, -5, -22, -5, -7},
            {11, -30.5f, 11, -22, 3, -22, 3, -10},
            {31, -20.5f, 31, -13, 22, -13, 22, -2, 14, -2},
            {34.8f, -7, 29, -7, 29, 9, 25, 9},
            {34.8f, 19, 29, 19, 29, 23, 25, 23}
    };

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private float cx;
    private float cy;
    private float unit;

    /** Sets where the picture goes. The background always fills the whole canvas. */
    void setScene(float left, float top, float width, float height) {
        cx = left + width / 2;
        cy = top + height / 2;
        unit = Math.min(width / 110, height / 104);
    }

    float nodeX(int i) {
        return cx + POSITIONS[i][0] * unit;
    }

    float nodeY(int i) {
        return cy + POSITIONS[i][1] * unit;
    }

    float nodeRadius() {
        return NODE_RADIUS * unit;
    }

    static int rgb(LedColor color) {
        if (color == null) {
            return 0xFF37474F;
        }
        switch (color) {
            case RED:
                return 0xFFE53935;
            case YELLOW:
                return 0xFFFDD835;
            case GREEN:
                return 0xFF43A047;
            case CYAN:
                return 0xFF26C6DA;
            case BLUE:
                return 0xFF1E63E9;
            case MAGENTA:
                return 0xFFD81BC4;
            default:
                return 0xFFFFFFFF;
        }
    }

    /** Pass null as the colour when the light is off. */
    void draw(Canvas canvas, int width, int height, LedColor lit, boolean connected) {
        drawBackground(canvas, width, height);
        drawTablet(canvas);
        drawArcs(canvas);
        for (int i = 0; i < NODES.length; i++) {
            drawWire(canvas, i, NODES[i] == lit);
        }
        drawHouse(canvas, lit);
        drawBadge(canvas, connected);
        for (int i = 0; i < NODES.length; i++) {
            drawNode(canvas, i, NODES[i] == lit);
        }
    }

    private void drawBackground(Canvas canvas, int width, int height) {
        fill(0xFFFFFFFF);
        paint.setShader(new LinearGradient(0, 0, 0, height,
                new int[]{0xFF8FB4CF, 0xFFD9A8A4, 0xFF7C6F83, 0xFF33414F},
                new float[]{0, 0.38f, 0.66f, 1}, Shader.TileMode.CLAMP));
        canvas.drawRect(0, 0, width, height, paint);
        glow(canvas, width * 0.2f, height * 0.12f, height * 0.6f, 0x99FFFFFF);
        glow(canvas, width * 0.75f, height * 0.1f, height * 0.5f, 0x88FF8A80);
        // Out-of-focus lights: x, y and radius as a part of the screen, then opacity.
        float[][] lights = {
                {0.08f, 0.16f, 0.13f, 34}, {0.24f, 0.06f, 0.09f, 40}, {0.42f, 0.13f, 0.16f, 28},
                {0.63f, 0.05f, 0.12f, 36}, {0.80f, 0.20f, 0.17f, 30}, {0.95f, 0.08f, 0.10f, 38},
                {0.03f, 0.50f, 0.09f, 22}, {0.90f, 0.55f, 0.11f, 20}
        };
        for (float[] l : lights) {
            fill(((int) l[3] << 24) | 0xFFFFFF);
            canvas.drawCircle(width * l[0], height * l[1], height * l[2], paint);
        }
    }

    private void drawTablet(Canvas canvas) {
        Path side = polygon(-52, 47, 52, 47, 51, 50, -51, 50);
        fill(0xFFB9C3CC);
        canvas.drawPath(side, paint);
        Path glass = polygon(-37, 28, 37, 28, 52, 47, -52, 47);
        fill(0xFFFFFFFF);
        paint.setShader(new LinearGradient(0, y(28), 0, y(47), 0xFF22303D, 0xFF101820, Shader.TileMode.CLAMP));
        canvas.drawPath(glass, paint);
        // Reflection of the house.
        fill(0xFFFFFFFF);
        paint.setShader(new LinearGradient(0, y(36), 0, y(46), 0x6645B0E6, 0x0045B0E6, Shader.TileMode.CLAMP));
        canvas.drawPath(polygon(-19, 36, 11, 38, 25, 32, 25, 40, 11, 46, -19, 45), paint);
    }

    private void drawArcs(Canvas canvas) {
        stroke(0x40FFFFFF, 0.35f);
        canvas.drawCircle(cx, y(8), 33 * unit, paint);
        canvas.drawCircle(cx, y(8), 36 * unit, paint);
        stroke(0x28FFFFFF, 1.2f);
        canvas.drawCircle(cx, y(8), 28 * unit, paint);
    }

    private void drawWire(Canvas canvas, int i, boolean active) {
        float[] w = WIRES[i];
        Path path = new Path();
        path.moveTo(x(w[0]), y(w[1]));
        for (int p = 2; p < w.length; p += 2) {
            path.lineTo(x(w[p]), y(w[p + 1]));
        }
        if (active && NODES[i] != null) {
            int color = rgb(NODES[i]) & 0xFFFFFF;
            stroke(0x55000000 | color, 3.2f);
            canvas.drawPath(path, paint);
            stroke(0xFF000000 | color, 1.5f);
            canvas.drawPath(path, paint);
        } else {
            stroke(0xE6FFFFFF, 0.55f);
            canvas.drawPath(path, paint);
        }
        fill(0xFFFFFFFF);
        canvas.drawCircle(x(w[0]), y(w[1]), 1.5f * unit, paint);
    }

    private void drawHouse(Canvas canvas, LedColor lit) {
        // Soft shadow on the glass.
        fill(0x55000000);
        canvas.drawPath(polygon(-20, 36, 11, 39, 27, 32, 22, 30, -18, 33), paint);
        // The right side: roof, then wall.
        solid(canvas, 0xFF1F7FA8, -4, -9, 10, -12, 25, 5, 11, 7.5f);
        solid(canvas, 0xFF17617F, 11, 7.5f, 25, 5, 25, 32, 11, 38);
        // The front.
        solid(canvas, 0xFF4DB6E8, -4, -9, 11, 7.5f, 11, 38, -19, 36, -19, 7);

        if (lit != null) {
            glow(canvas, x(-4), y(20), 17 * unit, 0xCC000000 | (rgb(lit) & 0xFFFFFF));
        }
        // Four window panes that show the colour of the light bar.
        int pane = lit == null ? 0xFF24505F : rgb(lit);
        solid(canvas, 0xFFF4F8FA, -12.5f, 11.5f, 4.5f, 12, 4.5f, 29.5f, -12.5f, 28.5f);
        solid(canvas, pane, -11, 13.2f, -5, 13.4f, -5, 19.4f, -11, 19.2f);
        solid(canvas, pane, -3, 13.4f, 3, 13.6f, 3, 19.8f, -3, 19.5f);
        solid(canvas, pane, -11, 21.2f, -5, 21.4f, -5, 27.4f, -11, 27.1f);
        solid(canvas, pane, -3, 21.5f, 3, 21.8f, 3, 27.9f, -3, 27.6f);
    }

    /** A tick when Home Assistant is connected, three dots while waiting. */
    private void drawBadge(Canvas canvas, boolean connected) {
        float bx = x(18);
        float by = y(35);
        fill(0xFFFFFFFF);
        canvas.drawCircle(bx, by, 5.4f * unit, paint);
        fill(connected ? 0xFF2E9E4F : 0xFFEF8F00);
        canvas.drawCircle(bx, by, 4.6f * unit, paint);
        if (connected) {
            Path tick = new Path();
            tick.moveTo(bx - 2.1f * unit, by + 0.1f * unit);
            tick.lineTo(bx - 0.6f * unit, by + 1.7f * unit);
            tick.lineTo(bx + 2.2f * unit, by - 1.6f * unit);
            stroke(0xFFFFFFFF, 1.1f);
            canvas.drawPath(tick, paint);
        } else {
            fill(0xFFFFFFFF);
            for (int i = -1; i <= 1; i++) {
                canvas.drawCircle(bx + i * 2 * unit, by, 0.65f * unit, paint);
            }
        }
    }

    private void drawNode(Canvas canvas, int i, boolean active) {
        float nx = nodeX(i);
        float ny = nodeY(i);
        LedColor color = NODES[i];
        int rgb = rgb(color);
        if (active) {
            glow(canvas, nx, ny, 18 * unit, 0xDD000000 | (rgb & 0xFFFFFF));
        }
        fill(active ? 0xFFFFFFFF : 0x80FFFFFF);
        canvas.drawPath(hexagon(nx, ny, (active ? 1.0f : 0.94f) * NODE_RADIUS * unit), paint);
        fill(rgb);
        canvas.drawPath(hexagon(nx, ny, 0.86f * NODE_RADIUS * unit), paint);

        boolean dark = color == LedColor.WHITE || color == LedColor.YELLOW || color == LedColor.CYAN;
        int ink = dark ? 0xFF1B2A33 : 0xFFFFFFFF;
        if (color == null) {
            drawPower(canvas, nx, ny - 2 * unit, ink);
        } else {
            drawBulb(canvas, nx, ny - 2 * unit, ink);
        }
        fill(ink);
        paint.setTypeface(Typeface.DEFAULT_BOLD);
        paint.setTextAlign(Paint.Align.CENTER);
        paint.setTextSize(2.7f * unit);
        canvas.drawText(label(i), nx, ny + 4.2f * unit, paint);
    }

    static String label(int i) {
        if (NODES[i] == null) {
            return "Off";
        }
        String name = NODES[i].name();
        return name.charAt(0) + name.substring(1).toLowerCase(java.util.Locale.ROOT);
    }

    private void drawBulb(Canvas canvas, float bx, float by, int ink) {
        stroke(ink, 0.55f);
        Path bulb = new Path();
        bulb.moveTo(bx - 1.1f * unit, by + 2.1f * unit);
        bulb.cubicTo(bx - 1.1f * unit, by + 0.9f * unit, bx - 2.6f * unit, by + 0.5f * unit, bx - 2.6f * unit, by - 1.1f * unit);
        bulb.cubicTo(bx - 2.6f * unit, by - 4.4f * unit, bx + 2.6f * unit, by - 4.4f * unit, bx + 2.6f * unit, by - 1.1f * unit);
        bulb.cubicTo(bx + 2.6f * unit, by + 0.5f * unit, bx + 1.1f * unit, by + 0.9f * unit, bx + 1.1f * unit, by + 2.1f * unit);
        bulb.close();
        canvas.drawPath(bulb, paint);
        canvas.drawLine(bx - 0.8f * unit, by + 3.1f * unit, bx + 0.8f * unit, by + 3.1f * unit, paint);
    }

    private void drawPower(Canvas canvas, float px, float py, int ink) {
        stroke(ink, 0.7f);
        Path ring = new Path();
        for (int a = -55; a <= 235; a += 10) {
            float ax = px + (float) Math.cos(Math.toRadians(a)) * 2.5f * unit;
            float ay = py + (float) Math.sin(Math.toRadians(a)) * 2.5f * unit;
            if (a == -55) {
                ring.moveTo(ax, ay);
            } else {
                ring.lineTo(ax, ay);
            }
        }
        canvas.drawPath(ring, paint);
        canvas.drawLine(px, py - 3.2f * unit, px, py - 0.3f * unit, paint);
    }

    private static Path hexagon(float hx, float hy, float r) {
        Path path = new Path();
        for (int k = 0; k < 6; k++) {
            double a = Math.toRadians(60 * k - 90);
            float px = hx + (float) Math.cos(a) * r;
            float py = hy + (float) Math.sin(a) * r;
            if (k == 0) {
                path.moveTo(px, py);
            } else {
                path.lineTo(px, py);
            }
        }
        path.close();
        return path;
    }

    private Path polygon(float... p) {
        Path path = new Path();
        path.moveTo(x(p[0]), y(p[1]));
        for (int k = 2; k < p.length; k += 2) {
            path.lineTo(x(p[k]), y(p[k + 1]));
        }
        path.close();
        return path;
    }

    /** A filled shape with slightly rounded corners. */
    private void solid(Canvas canvas, int color, float... points) {
        Path path = polygon(points);
        fill(color);
        canvas.drawPath(path, paint);
        stroke(color, 0.8f);
        canvas.drawPath(path, paint);
    }

    private void glow(Canvas canvas, float gx, float gy, float r, int color) {
        fill(0xFFFFFFFF);
        paint.setShader(new RadialGradient(gx, gy, r, color, color & 0xFFFFFF, Shader.TileMode.CLAMP));
        canvas.drawCircle(gx, gy, r, paint);
    }

    private void fill(int color) {
        paint.setShader(null);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(color);
    }

    private void stroke(int color, float width) {
        paint.setShader(null);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(width * unit);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeJoin(Paint.Join.ROUND);
        paint.setColor(color);
    }

    private float x(float units) {
        return cx + units * unit;
    }

    private float y(float units) {
        return cy + units * unit;
    }
}
