package io.github.belmantegu.castlevaniarecomp;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;


/**
 * Grupo "Siga os canais" (mesmas proporcoes do port do Goose): uma pilula com o titulo sobre duas
 * placas escuras quadradas com os logos e os nomes, contorno vermelho enquanto pressionado e uma
 * confirmacao que mostra o dominio de destino antes de abrir o navegador. Tudo escala com o lado da
 * placa (104 px em 1080 px de altura de tela). Desenhado e tocado por {@link BlockView}.
 */
final class ChannelPlates {
    static final String[][] CHANNELS = {
        {"channel_belmante", "Belmante", "https://www.youtube.com/@belmante"},
        {"channel_bruno", "Bruno", "https://www.youtube.com/@BrunoSousaf"},
    };
    private static final int SURFACE = 0xCC0F121A, FOCUS = 0xFFED1C24;

    private final ChannelUi ui;
    private final Bitmap[] img = new Bitmap[CHANNELS.length];
    final boolean pt;
    String labelText = "Siga os canais";
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    final RectF[] plates = {new RectF(), new RectF()};   // quadrados dos logos
    final RectF[] rows = {new RectF(), new RectF()};     // logo + nome: area de toque
    private final RectF[] names = {new RectF(), new RectF()};
    final RectF pill = new RectF(), bounds = new RectF();
    private float side;
    /** Logos lado a lado (menu inicial, embaixo no centro); falso = empilhados (tela de bloqueio). */
    boolean horizontal;
    int down = -1;       // linha pressionada
    int pending = -1;    // canal aguardando confirmacao
    private final RectF box = new RectF(), cancel = new RectF(), open = new RectF();

    ChannelPlates(Context c) {
        ui = ChannelUi.get(c);
        pt = true;  // textos fixos em portugues
        for (int i = 0; i < CHANNELS.length; i++) {
            int res = c.getResources().getIdentifier(CHANNELS[i][0], "drawable", c.getPackageName());
            if (res != 0) img[i] = BitmapFactory.decodeResource(c.getResources(), res);
        }
    }

    String label() { return labelText; }

    private float gap(float side) { return side * 0.16f; }
    private float labelPx(float side) { return side * 0.30f; }
    private float pillH(float side) { return side * 0.46f; }
    private float namePx(float side) { return side * 0.34f; }

    /** Largura e altura do grupo para placas de {@code side} pixels. */
    float[] measure(float side) {
        float w = ui.width(label(), labelPx(side)) + side * 0.35f;
        if (horizontal) {
            float row = (CHANNELS.length - 1) * gap(side) * 2f;
            for (String[] ch : CHANNELS) row += side + side * 0.12f + ui.width(ch[1], namePx(side)) + side * 0.4f;
            return new float[] {Math.max(w, row), pillH(side) + gap(side) + side};
        }
        for (String[] ch : CHANNELS) w = Math.max(w, side + side * 0.12f + ui.width(ch[1], namePx(side)) + side * 0.4f);
        return new float[] {w, pillH(side) + gap(side) + CHANNELS.length * side + (CHANNELS.length - 1) * gap(side)};
    }

    /**
     * Posiciona o grupo com o canto superior esquerdo em (left, top). Tudo alinhado a esquerda:
     * titulo, logos e nomes, empilhados com o mesmo espaco entre linhas.
     */
    void layoutAt(float left, float top, float side) {
        this.side = side;
        final float[] m = measure(side);
        final float g = gap(side);
        bounds.set(left, top, left + m[0], top + m[1]);
        pill.set(left, top, left + ui.width(label(), labelPx(side)) + side * 0.35f, top + pillH(side));
        float y = pill.bottom + g;
        float x = left;
        for (int i = 0; i < plates.length; i++) {
            plates[i].set(x, y, x + side, y + side);
            final float nw = ui.width(CHANNELS[i][1], namePx(side)) + side * 0.4f, nh = side * 0.62f;
            names[i].set(plates[i].right + side * 0.12f, y + (side - nh) / 2f, plates[i].right + side * 0.12f + nw, y + (side + nh) / 2f);
            rows[i].set(x, y, names[i].right, y + side);
            if (horizontal) x = names[i].right + g * 2f;
            else y += side + g;
        }
    }

    int plateAt(float x, float y) {
        for (int i = 0; i < rows.length; i++) if (rows[i].contains(x, y)) return i;
        return -1;
    }

    /** Totalmente opaco: a opacidade dos controles nunca vale para os logos. */
    void draw(Canvas c) {
        final float r = side * 0.173f, inset = side * 0.058f;
        p.setStyle(Paint.Style.FILL);
        p.setColor(SURFACE);
        c.drawRoundRect(pill, side * 0.115f, side * 0.115f, p);
        ui.textCentered(c, label(), pill, labelPx(side), ChannelUi.WHITE, true);
        for (int i = 0; i < plates.length; i++) {
            final RectF pl = plates[i];
            p.setStyle(Paint.Style.FILL);
            p.setColor(SURFACE);
            c.drawRoundRect(pl, r, r, p);
            c.drawRoundRect(names[i], side * 0.115f, side * 0.115f, p);
            ui.textCentered(c, CHANNELS[i][1], names[i], namePx(side), ChannelUi.WHITE, true);
            if (img[i] != null) {
                final RectF in = new RectF(pl.left + inset, pl.top + inset, pl.right - inset, pl.bottom - inset);
                final Path clip = new Path();
                clip.addRoundRect(in, r - inset, r - inset, Path.Direction.CW);
                c.save();
                c.clipPath(clip);
                c.drawBitmap(img[i], null, in, p);
                c.restore();
            }
            if (down == i) {
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(side * 0.029f);
                p.setColor(FOCUS);
                c.drawRoundRect(pl, r, r, p);
                c.drawRoundRect(names[i], side * 0.115f, side * 0.115f, p);
            }
        }
    }
    // --- dialogo de confirmacao -------------------------------------------------------------------

    private String domain() {
        return android.net.Uri.parse(CHANNELS[pending][2]).getHost();
    }

    void drawDialog(Canvas c, int w, int h) {
        if (pending < 0) return;
        final float s = h / 1080f;
        p.setStyle(Paint.Style.FILL);
        p.setColor(0x8C000000);
        c.drawRect(0, 0, w, h, p);
        final float bw = 700 * s, bh = 300 * s;
        box.set((w - bw) / 2f, (h - bh) / 2f, (w + bw) / 2f, (h + bh) / 2f);
        ui.panel(c, box);
        final String name = CHANNELS[pending][1];
        final String msg = (pt ? "Abrir " : "Open ") + domain() + (pt ? " no navegador?" : " in your browser?");
        final float fit = Math.min(34 * s, (bw - 70 * s) / Math.max(1f, ui.width(msg, 1f)));
        ui.textCentered(c, name, new RectF(box.left, box.top + 28 * s, box.right, box.top + 88 * s), 42 * s, ChannelUi.WHITE, true);
        ui.textCentered(c, msg, new RectF(box.left, box.top + 100 * s, box.right, box.top + 150 * s), fit, ChannelUi.WHITE, true);
        final float bwid = 250 * s, bhei = 70 * s, by = box.bottom - bhei - 32 * s;
        cancel.set(box.centerX() - bwid - 14 * s, by, box.centerX() - 14 * s, by + bhei);
        open.set(box.centerX() + 14 * s, by, box.centerX() + 14 * s + bwid, by + bhei);
        ui.bar(c, cancel, ChannelUi.BLACK);
        ui.frame(c, cancel, 3 * s, ChannelUi.WHITE);
        ui.textCentered(c, pt ? "Cancelar" : "Cancel", cancel, 34 * s, ChannelUi.WHITE, true);
        ui.bar(c, open, ChannelUi.RED);
        ui.frame(c, open, 3 * s, ChannelUi.WHITE);
        ui.textCentered(c, pt ? "Abrir" : "Open", open, 34 * s, ChannelUi.WHITE, true);
    }

    /** Toque solto no dialogo: 1 = abrir o link, 0 = cancelar, -1 = nada. */
    int dialogTap(float x, float y) {
        if (open.contains(x, y)) return 1;
        if (cancel.contains(x, y) || !box.contains(x, y)) return 0;
        return -1;
    }

    String pendingUrl() { return pending < 0 ? null : CHANNELS[pending][2]; }
}

