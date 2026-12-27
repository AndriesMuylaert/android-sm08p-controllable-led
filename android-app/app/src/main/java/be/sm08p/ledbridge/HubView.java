package be.sm08p.ledbridge;

import android.content.Context;
import android.graphics.Canvas;
import android.view.View;
import android.view.ViewGroup;

/** Puts the picture and the information panel next to each other, or below each other in portrait. */
final class HubView extends ViewGroup {
    interface OnPick {
        /** Null means off. */
        void pick(LedColor color);
    }

    private final HubPainter painter = new HubPainter();
    private final View[] nodes = new View[HubPainter.NODES.length];
    private final View panel;
    private LedColor lit;
    private boolean connected;

    HubView(Context context, View panel, final OnPick onPick) {
        super(context);
        setWillNotDraw(false);
        for (int i = 0; i < nodes.length; i++) {
            final LedColor color = HubPainter.NODES[i];
            // Invisible, because the painter draws the hexagons. This handles touch and screen readers.
            View node = new View(context);
            node.setContentDescription(HubPainter.label(i));
            node.setOnClickListener(new OnClickListener() {
                @Override
                public void onClick(View v) {
                    onPick.pick(color);
                }
            });
            nodes[i] = node;
            addView(node);
        }
        this.panel = panel;
        addView(panel);
    }

    /** Pass null as the colour when the light is off. */
    void show(LedColor newLit, boolean newConnected) {
        if (lit != newLit || connected != newConnected) {
            lit = newLit;
            connected = newConnected;
            invalidate();
        }
    }

    private boolean landscape(int width, int height) {
        return width > height;
    }

    private int panelWidth(int width) {
        int wanted = Math.round(360 * getResources().getDisplayMetrics().density);
        return Math.min(wanted, Math.round(width * 0.42f));
    }

    private int sceneHeight(int width, int height) {
        return Math.min(Math.round(width * 0.95f), Math.round(height * 0.6f));
    }

    @Override
    protected void onMeasure(int widthSpec, int heightSpec) {
        int w = MeasureSpec.getSize(widthSpec);
        int h = MeasureSpec.getSize(heightSpec);
        setMeasuredDimension(w, h);
        boolean side = landscape(w, h);
        panel.measure(
                MeasureSpec.makeMeasureSpec(side ? panelWidth(w) : w, MeasureSpec.EXACTLY),
                MeasureSpec.makeMeasureSpec(side ? h : h - sceneHeight(w, h), MeasureSpec.EXACTLY));
    }

    @Override
    protected void onLayout(boolean changed, int l, int t, int r, int b) {
        int w = r - l;
        int h = b - t;
        if (landscape(w, h)) {
            int split = w - panelWidth(w);
            painter.setScene(0, 0, split, h);
            panel.layout(split, 0, w, h);
        } else {
            int split = sceneHeight(w, h);
            painter.setScene(0, 0, w, split);
            panel.layout(0, split, w, h);
        }
        int radius = Math.round(painter.nodeRadius());
        for (int i = 0; i < nodes.length; i++) {
            int x = Math.round(painter.nodeX(i));
            int y = Math.round(painter.nodeY(i));
            nodes[i].measure(MeasureSpec.makeMeasureSpec(2 * radius, MeasureSpec.EXACTLY),
                    MeasureSpec.makeMeasureSpec(2 * radius, MeasureSpec.EXACTLY));
            nodes[i].layout(x - radius, y - radius, x + radius, y + radius);
        }
    }

    @Override
    protected void onDraw(Canvas canvas) {
        painter.draw(canvas, getWidth(), getHeight(), lit, connected);
    }
}
