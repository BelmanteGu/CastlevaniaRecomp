package io.github.belmantegu.castlevaniarecomp;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;

/**
 * Visual do menu do editor de controles: paleta vermelho / preto / branco, fonte do sistema em
 * negrito e formas simples (painel escuro, seta de selecao, barras). Nao usa arte do jogo.
 */
final class ChannelUi {
    static final int RED = 0xFFB3101A, RED_HI = 0xFFE0222B, BLACK = 0xFF000000, WHITE = 0xFFFFFFFF,
        PANEL = 0xF2101010, GREY = 0xFF8C8C8C;

    static final int ICON_GAUGE = 0, ICON_SCREEN = 1, ICON_PAD = 2;

    private static ChannelUi instance;

    static synchronized ChannelUi get(Context c) {
        if (instance == null) instance = new ChannelUi();
        return instance;
    }

    private final Paint fallback = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint shape = new Paint(Paint.ANTI_ALIAS_FLAG);

    private ChannelUi() {
        fallback.setTypeface(Typeface.DEFAULT_BOLD);
    }

    // --- texto ---------------------------------------------------------------------------------

    /** Largura de {@code s} quando a linha tem {@code px} de altura. */
    float width(String s, float px) {
        fallback.setTextSize(px * 0.78f);
        return fallback.measureText(s);
    }

    /** Desenha {@code s} com o canto superior esquerdo da linha em (x, y); sombra preta leve. */
    void text(Canvas c, String s, float x, float y, float px, int color, boolean shadow) {
        fallback.setTextSize(px * 0.78f);
        if (shadow) {
            fallback.setColor(BLACK);
            c.drawText(s, x + px * 0.06f, y + px * 0.06f + px * 0.78f, fallback);
        }
        fallback.setColor(color);
        c.drawText(s, x, y + px * 0.78f, fallback);
    }

    void textCentered(Canvas c, String s, RectF r, float px, int color, boolean shadow) {
        float w = width(s, px);
        text(c, s, r.centerX() - w / 2f, r.centerY() - px / 2f, px, color, shadow);
    }

    // --- formas --------------------------------------------------------------------------------

    /** Painel escuro com borda branca. */
    void panel(Canvas c, RectF r) {
        shape.setStyle(Paint.Style.FILL);
        shape.setColor(PANEL);
        c.drawRoundRect(r, 14f, 14f, shape);
        shape.setStyle(Paint.Style.STROKE);
        shape.setStrokeWidth(4f);
        shape.setColor(WHITE);
        c.drawRoundRect(r, 14f, 14f, shape);
    }

    /** Seta de selecao apontando para a direita, centrada em (cx, cy), com altura {@code h}. */
    void arrow(Canvas c, float cx, float cy, float h) {
        final float w = h * 0.9f;
        shape.setStyle(Paint.Style.FILL);
        shape.setColor(WHITE);
        Path p = new Path();
        p.moveTo(cx - w / 2f, cy - h / 2f);
        p.lineTo(cx + w / 2f, cy);
        p.lineTo(cx - w / 2f, cy + h / 2f);
        p.close();
        c.drawPath(p, shape);
    }

    /** Icones pequenos de secao, centrados em (cx, cy), com {@code s} de largura. */
    void icon(Canvas c, int kind, float cx, float cy, float s, int color) {
        final float u = s / 10f, l = cx - s / 2f, t = cy - s / 2f;
        shape.setColor(color);
        shape.setStrokeWidth(Math.max(2f, u * 0.9f));
        shape.setStrokeCap(Paint.Cap.ROUND);
        shape.setStyle(Paint.Style.STROKE);
        if (kind == ICON_GAUGE) {
            c.drawArc(new RectF(l, t + u, l + s, t + s + u), 180f, 180f, false, shape);
            c.drawLine(cx, cy + u * 2f, cx + u * 2.6f, cy - u * 1.6f, shape);
            shape.setStyle(Paint.Style.FILL);
            c.drawCircle(cx, cy + u * 2f, u * 0.9f, shape);
        } else if (kind == ICON_SCREEN) {
            c.drawRoundRect(new RectF(l, t + u, l + s, t + s - u * 2.4f), u, u, shape);
            c.drawLine(cx, t + s - u * 2.4f, cx, t + s - u * 0.6f, shape);
            c.drawLine(cx - u * 2f, t + s - u * 0.6f, cx + u * 2f, t + s - u * 0.6f, shape);
        } else {
            c.drawRoundRect(new RectF(l - u * 0.6f, t + u * 2f, l + s + u * 0.6f, t + s - u * 1.6f), u * 2.6f, u * 2.6f, shape);
            c.drawLine(l + u * 1.8f, cy - u * 0.2f, l + u * 4f, cy - u * 0.2f, shape);
            c.drawLine(l + u * 2.9f, cy - u * 1.3f, l + u * 2.9f, cy + u * 0.9f, shape);
            shape.setStyle(Paint.Style.FILL);
            c.drawCircle(l + s - u * 2.6f, cy - u * 0.9f, u * 0.8f, shape);
            c.drawCircle(l + s - u * 1.1f, cy + u * 0.5f, u * 0.8f, shape);
        }
        shape.setStrokeCap(Paint.Cap.BUTT);
    }

    /** Barra cheia (selecao, trilho e preenchimento de slider). */
    void bar(Canvas c, RectF r, int color) {
        shape.setStyle(Paint.Style.FILL);
        shape.setColor(color);
        c.drawRect(r, shape);
    }

    void frame(Canvas c, RectF r, float w, int color) {
        shape.setStyle(Paint.Style.STROKE);
        shape.setStrokeWidth(w);
        shape.setColor(color);
        c.drawRect(r, shape);
    }
}
