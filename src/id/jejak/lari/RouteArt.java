package id.jejak.lari;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.*;
import android.view.View;

/** Gambar pembuka: jalan kota dan satu garis lari yang tergambar sekali. */
final class RouteArt extends View {
    private static final float[][] ROADS = { // koordinat 0 sampai 100
            {-5, 22, 40, 17, 105, 30}, {-5, 48, 30, 45, 62, 52, 105, 47}, {-5, 76, 45, 71, 105, 80}, {16, -5, 20, 45, 12, 105}, {44, -5, 41, 45, 48, 105}, {76, -5, 72, 50, 82, 105},
            {-5, 34, 18, 32, 42, 33}, {42, 60, 74, 63, 105, 62}, {30, 18, 31, 46}, {58, 20, 60, 52, 57, 74}, {88, 27, 90, 48}, {28, 45, 29, 73}, {-5, 90, 46, 88, 105, 94}, {-5, 8, 43, 5, 105, 14}, {64, 77, 66, 105}, {30, 72, 28, 105}};
    private static final float[] RUN = {19, 33, 19.4f, 45, 16.1f, 74, 45, 71, 57.5f, 73, 60, 52, 72, 49.5f, 74, 24, 40, 17.5f, 30, 18.5f, 31, 40};
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private float f = 1;

    RouteArt(Context c) { super(c); setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO); }

    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        if (!ValueAnimator.areAnimatorsEnabled()) return;
        ValueAnimator a = ValueAnimator.ofFloat(0, 1); f = 0;
        a.setDuration(1600); a.setStartDelay(250); a.setInterpolator(new android.view.animation.PathInterpolator(0.65f, 0, 0.35f, 1));
        a.addUpdateListener(x -> { f = (float) x.getAnimatedValue(); invalidate(); }); a.start();
    }

    private Path path(float[] a, float r) {
        Path q = new Path(); float w = getWidth() / 100f, h = getHeight() / 100f;
        for (int i = 0; i < a.length; i += 2) if (i == 0) q.moveTo(a[0] * w, a[1] * h); else q.lineTo(a[i] * w, a[i + 1] * h);
        p.setPathEffect(new CornerPathEffect(r)); return q;
    }

    @Override protected void onDraw(Canvas c) {
        p.setStyle(Paint.Style.STROKE); p.setStrokeCap(Paint.Cap.ROUND); p.setStrokeJoin(Paint.Join.ROUND);
        for (int i = 0; i < ROADS.length; i++) { Path q = path(ROADS[i], Ui.dp(30)); p.setColor(Ui.a(Ui.fg, i < 6 ? 46 : 26)); p.setStrokeWidth(Ui.dp(i < 6 ? 6 : 3)); c.drawPath(q, p); }
        PathMeasure m = new PathMeasure(path(RUN, 0), false); Path s = new Path(); float len = m.getLength() * f;
        m.getSegment(0, Math.max(1, len), s, true);
        p.setPathEffect(new CornerPathEffect(Ui.dp(12)));
        p.setColor(Ui.INK); p.setStrokeWidth(Ui.dp(11)); c.drawPath(s, p);
        p.setColor(Ui.AC); p.setStrokeWidth(Ui.dp(7)); c.drawPath(s, p);
        p.setPathEffect(null); p.setStyle(Paint.Style.FILL);
        float[] at = new float[2]; m.getPosTan(0, at, null); dot(c, at, 8, Ui.fg, Ui.bg);
        m.getPosTan(len, at, null); dot(c, at, 13, Ui.fg, Ui.AC);
    }

    private void dot(Canvas c, float[] a, int r, int out, int in) { p.setColor(out); c.drawCircle(a[0], a[1], Ui.dp(r), p); p.setColor(in); c.drawCircle(a[0], a[1], Ui.dp(r) * 0.6f, p); }
}
