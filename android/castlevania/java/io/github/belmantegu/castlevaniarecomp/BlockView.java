package io.github.belmantegu.castlevaniarecomp;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.text.Layout;
import android.text.StaticLayout;
import android.text.TextPaint;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;

import java.util.function.Consumer;

/**
 * Desenho e entrada da tela de bloqueio (BlockActivity), conforme a previa aprovada: fundo liso
 * #16171b, icone Lucide shield-alert (traco 1,6 no viewBox 24, vermelho #EF4444, sem preenchimento),
 * "App modificado", "Instale a versao original.", dois botoes de logo e Sair, todos pretos sem borda
 * (foco / pressionado #1C1C20) e a assinatura atual em cinza no rodape. Todas as medidas sao fracoes
 * de min(largura, altura): largura/altura >= 1,3 poe o icone a esquerda e o resto empilhado a direita,
 * alinhado a esquerda; senao tudo empilhado e centralizado. Sem animacao: so redesenha ao tocar ou
 * navegar.
 */
final class BlockView extends View {
    private static final int BG = 0xFF16171B, RED = 0xFFEF4444, MUTE = 0xFF9B9BA3, BTN = 0xFF000000,
        HOT = 0xFF1C1C20, SIG = 0xFF6F7078, WHITE = 0xFFFFFFFF;
    private static final String[][] CH = {
        {"channel_belmante", "Belmante", "https://www.youtube.com/@belmante"},
        {"channel_bruno", "Bruno", "https://www.youtube.com/@BrunoSousaf"},
    };
    private static final int EXIT = 2;

    private final String hex;
    private final Bitmap[] logo = new Bitmap[2];
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final TextPaint text = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final Path shield = new Path();
    private final RectF[] btn = {new RectF(), new RectF(), new RectF()};
    private final RectF box = new RectF(), cancel = new RectF(), open = new RectF();
    private float m, iconX, iconY, iconS, titleX, titleY, titleP, subY, subP, nameP, exitP, logoS, rad;
    private float sigY;
    private int focus = -1, down = -1;       // botao com foco (gamepad) / pressionado (toque)
    private int pending = -1, dialogFocus;   // canal aguardando confirmacao; 0 Cancelar, 1 Abrir
    private boolean landscape;
    private StaticLayout sigLayout;

    Consumer<String> onOpenUrl;
    Runnable onExit;

    BlockView(Context c, String hex) {
        super(c);
        this.hex = hex;
        for (int i = 0; i < 2; i++) {
            final int res = c.getResources().getIdentifier(CH[i][0], "drawable", c.getPackageName());
            if (res != 0) logo[i] = BitmapFactory.decodeResource(c.getResources(), res);
        }
        stroke.setStyle(Paint.Style.STROKE);
        stroke.setStrokeCap(Paint.Cap.ROUND);
        stroke.setStrokeJoin(Paint.Join.ROUND);
        stroke.setColor(RED);
        buildShield();
        setFocusable(false);
    }

    /** Caminho do Lucide shield-alert (viewBox 24); os arcos pequenos viram quartos de circulo / quadraticas. */
    private void buildShield() {
        final Path p = shield;
        p.moveTo(20, 13);
        p.cubicTo(20, 18, 16.5f, 20.5f, 12.34f, 21.95f);
        p.quadTo(12.005f, 22.06f, 11.67f, 21.94f);
        p.cubicTo(7.5f, 20.5f, 4, 18, 4, 13);
        p.lineTo(4, 6);
        p.arcTo(new RectF(4, 5, 6, 7), 180, 90);
        p.cubicTo(7, 5, 9.5f, 3.8f, 11.24f, 2.28f);
        p.quadTo(12, 1.72f, 12.76f, 2.28f);
        p.cubicTo(14.51f, 3.81f, 17, 5, 19, 5);
        p.arcTo(new RectF(18, 5, 20, 7), 270, 90);
        p.close();
    }

    // --- medidas -------------------------------------------------------------------------------

    private float textW(String s, float px, boolean bold) {
        text.setTypeface(bold ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
        text.setTextSize(px);
        return text.measureText(s);
    }

    private float btnW(int i) {
        return 0.014f * m + logoS + 0.02f * m + textW(CH[i][1], nameP, true) + 0.032f * m;
    }

    @Override
    protected void onSizeChanged(int w, int h, int ow, int oh) {
        m = Math.min(w, h);
        landscape = (float) w / h >= 1.3f;
        iconS = Math.min(0.30f * m, 0.52f * w);
        titleP = Math.min(0.08f * m, 0.13f * w);
        subP = Math.min(0.04f * m, 0.06f * w);
        nameP = Math.min(0.04f * m, 0.06f * w);
        exitP = Math.min(0.038f * m, 0.056f * w);
        logoS = Math.min(0.10f * m, 0.16f * w);
        rad = 0.024f * m;
        final float titleH = titleP * 1.05f, subH = subP * 1.3f, txtGap = 0.018f * m;
        final float txtH = titleH + txtGap + subH;
        final float txtW = Math.max(textW("App modificado", titleP, true), textW("Instale a versão original.", subP, false));
        final float btnH = logoS + 0.028f * m;
        final float logosW = btnW(0) + btnW(1) + 0.024f * m;
        final float exitW = textW("Sair", exitP, true) + 0.18f * m, exitH = exitP * 1.2f + 0.036f * m;
        final float rightW = Math.max(txtW, Math.max(logosW, exitW));
        if (landscape) {
            final float gap = 0.05f * m, colGap = 0.09f * m;
            final float rightH = txtH + gap + btnH + gap + exitH;
            final float x0 = (w - (iconS + colGap + rightW)) / 2f, y0 = (h - rightH) / 2f;
            iconX = x0;
            iconY = (h - iconS) / 2f;
            final float rx = x0 + iconS + colGap;
            titleX = rx;
            place(rx, y0, titleH, txtGap, btnH, gap, exitW, exitH, false, rightW);
        } else {
            final float gap = 0.04f * m;
            final float total = iconS + gap + txtH + gap + btnH + gap + exitH;
            final float y0 = (h - total) / 2f;
            iconX = (w - iconS) / 2f;
            iconY = y0;
            place(0, y0 + iconS + gap, titleH, txtGap, btnH, gap, exitW, exitH, true, w);
        }
        final float sw = w - 0.06f * m;
        // Paint proprio: o StaticLayout guarda a referencia e desenha com o estado do paint no momento do draw.
        final TextPaint sp = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        sp.setTypeface(Typeface.DEFAULT);
        sp.setTextSize(Math.min(0.023f * m, 0.034f * w));
        sp.setColor(SIG);
        final String sig = "Assinatura deste app " + hex.replace(":", ":​") + " · CC-SIG-01";
        sigLayout = StaticLayout.Builder.obtain(sig, 0, sig.length(), sp, Math.max(1, Math.round(sw)))
            .setAlignment(Layout.Alignment.ALIGN_CENTER).build();
        sigY = h - 0.022f * m - sigLayout.getHeight();
    }

    /** Coloca titulo, frase e botoes a partir de y0. centered: centraliza em [0, areaW]; senao alinha em x. */
    private void place(float x, float y0, float titleH, float txtGap, float btnH, float gap, float exitW, float exitH,
                       boolean centered, float areaW) {
        final float subH = subP * 1.3f;
        final float tw = textW("App modificado", titleP, true), sw = textW("Instale a versão original.", subP, false);
        titleY = y0;
        subY = y0 + titleH + txtGap;
        final float by = y0 + titleH + txtGap + subH + gap;
        final float logosW = btnW(0) + btnW(1) + 0.024f * m;
        float lx = centered ? (areaW - logosW) / 2f : x;
        btn[0].set(lx, by, lx + btnW(0), by + btnH);
        btn[1].set(btn[0].right + 0.024f * m, by, btn[0].right + 0.024f * m + btnW(1), by + btnH);
        final float ex = centered ? (areaW - exitW) / 2f : x;
        btn[EXIT].set(ex, by + btnH + gap, ex + exitW, by + btnH + gap + exitH);
        if (centered) { titleX = (areaW - tw) / 2f; subX = (areaW - sw) / 2f; } else { titleX = x; subX = x; }
    }

    private float subX;

    // --- desenho -------------------------------------------------------------------------------

    private void drawText(Canvas c, String s, float x, float top, float px, int color, boolean bold) {
        text.setTypeface(bold ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
        text.setTextSize(px);
        text.setColor(color);
        c.drawText(s, x, top + px * 0.88f, text);
    }

    private void drawButton(Canvas c, RectF r, int i) {
        fill.setColor(focus == i || down == i ? HOT : BTN);
        c.drawRoundRect(r, rad, rad, fill);
    }

    @Override
    protected void onDraw(Canvas c) {
        c.drawColor(BG);
        // icone: shield-alert, traco 1,6/24, sem preenchimento
        c.save();
        c.translate(iconX, iconY);
        c.scale(iconS / 24f, iconS / 24f);
        stroke.setStrokeWidth(1.6f);
        c.drawPath(shield, stroke);
        c.drawLine(12, 8, 12, 12, stroke);
        c.drawLine(12, 16, 12.01f, 16, stroke);
        c.restore();
        drawText(c, "App modificado", titleX, titleY, titleP, WHITE, true);
        drawText(c, "Instale a versão original.", subX, subY, subP, MUTE, false);
        for (int i = 0; i < 2; i++) {
            final RectF r = btn[i];
            drawButton(c, r, i);
            final float pad = 0.014f * m;
            final RectF img = new RectF(r.left + pad, r.top + pad, r.left + pad + logoS, r.top + pad + logoS);
            if (logo[i] != null) {
                final Path clip = new Path();
                clip.addRoundRect(img, 0.016f * m, 0.016f * m, Path.Direction.CW);
                c.save();
                c.clipPath(clip);
                c.drawBitmap(logo[i], null, img, fill);
                c.restore();
            }
            drawText(c, CH[i][1], img.right + 0.02f * m, r.centerY() - nameP * 0.5f, nameP, WHITE, true);
        }
        drawButton(c, btn[EXIT], EXIT);
        drawText(c, "Sair", btn[EXIT].centerX() - textW("Sair", exitP, true) / 2f, btn[EXIT].centerY() - exitP * 0.5f, exitP, WHITE, true);
        c.save();
        c.translate(0.03f * m, sigY);
        sigLayout.draw(c);
        c.restore();
        if (pending >= 0) drawDialog(c);
    }

    private static String shortUrl(String url) {
        return url.replace("https://", "").replace("www.", "");
    }

    private void drawDialog(Canvas c) {
        fill.setColor(0xB0000000);
        c.drawRect(0, 0, getWidth(), getHeight(), fill);
        final String msg = "Abrir " + shortUrl(CH[pending][2]) + " no navegador?";
        final float msgP = Math.min(0.036f * m, 0.05f * getWidth()), nameSz = 0.05f * m, bp = 0.04f * m;
        final float bw = Math.min(getWidth() * 0.92f, Math.max(textW(msg, msgP, false) + 2 * bp, 0.9f * m));
        final float bh = nameSz * 1.2f + msgP * 1.3f + 0.2f * m;
        box.set((getWidth() - bw) / 2f, (getHeight() - bh) / 2f, (getWidth() + bw) / 2f, (getHeight() + bh) / 2f);
        fill.setColor(BTN);
        c.drawRoundRect(box, rad, rad, fill);
        drawText(c, CH[pending][1], box.centerX() - textW(CH[pending][1], nameSz, true) / 2f, box.top + bp, nameSz, WHITE, true);
        drawText(c, msg, box.centerX() - textW(msg, msgP, false) / 2f, box.top + bp + nameSz * 1.3f, msgP, MUTE, false);
        final float bwid = (bw - 3 * bp) / 2f, bhei = 0.085f * m, by = box.bottom - bp - bhei;
        cancel.set(box.left + bp, by, box.left + bp + bwid, by + bhei);
        open.set(cancel.right + bp, by, cancel.right + bp + bwid, by + bhei);
        fill.setColor(dialogFocus == 0 || down == 10 ? HOT : 0xFF0A0A0C);
        c.drawRoundRect(cancel, rad, rad, fill);
        fill.setColor(dialogFocus == 1 || down == 11 ? HOT : 0xFF0A0A0C);
        c.drawRoundRect(open, rad, rad, fill);
        final float lp = Math.min(0.036f * m, 0.05f * getWidth());
        drawText(c, "Cancelar", cancel.centerX() - textW("Cancelar", lp, true) / 2f, cancel.centerY() - lp / 2f, lp, WHITE, true);
        drawText(c, "Abrir", open.centerX() - textW("Abrir", lp, true) / 2f, open.centerY() - lp / 2f, lp, WHITE, true);
    }

    // --- acoes ---------------------------------------------------------------------------------

    private void activate(int i) {
        if (i == EXIT) { if (onExit != null) onExit.run(); }
        else if (i >= 0) { pending = i; dialogFocus = 0; invalidate(); }
    }

    private void answer(boolean yes) {
        final String url = pending >= 0 ? CH[pending][2] : null;
        pending = -1;
        down = -1;
        invalidate();
        if (yes && url != null && onOpenUrl != null) onOpenUrl.accept(url);
    }

    private int buttonAt(float x, float y) {
        for (int i = 0; i < btn.length; i++) if (btn[i].contains(x, y)) return i;
        return -1;
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        final float x = e.getX(), y = e.getY();
        final int a = e.getActionMasked();
        if (pending >= 0) {
            final int hit = cancel.contains(x, y) ? 10 : open.contains(x, y) ? 11 : -1;
            if (a == MotionEvent.ACTION_DOWN) { down = hit; invalidate(); }
            else if (a == MotionEvent.ACTION_UP) {
                if (hit == 11 && down == 11) answer(true);
                else if (hit == 10 || !box.contains(x, y)) answer(false);
                else { down = -1; invalidate(); }
            } else if (a == MotionEvent.ACTION_CANCEL) { down = -1; invalidate(); }
            return true;
        }
        if (a == MotionEvent.ACTION_DOWN) { down = buttonAt(x, y); invalidate(); }
        else if (a == MotionEvent.ACTION_UP) {
            final int hit = buttonAt(x, y), was = down;
            down = -1;
            invalidate();
            if (hit >= 0 && hit == was) activate(hit);
        } else if (a == MotionEvent.ACTION_CANCEL) { down = -1; invalidate(); }
        return true;
    }

    /** Gamepad / teclado: D-pad move o foco, A ativa, B / Voltar cancela o dialogo ou sai. */
    boolean onKey(KeyEvent e) {
        final int k = e.getKeyCode();
        if (e.getAction() != KeyEvent.ACTION_DOWN) return k == KeyEvent.KEYCODE_BACK;
        final boolean ok = k == KeyEvent.KEYCODE_BUTTON_A || k == KeyEvent.KEYCODE_ENTER || k == KeyEvent.KEYCODE_DPAD_CENTER;
        final boolean back = k == KeyEvent.KEYCODE_BACK || k == KeyEvent.KEYCODE_BUTTON_B;
        if (pending >= 0) {
            if (k == KeyEvent.KEYCODE_DPAD_LEFT || k == KeyEvent.KEYCODE_DPAD_RIGHT) { dialogFocus ^= 1; invalidate(); }
            else if (ok) answer(dialogFocus == 1);
            else if (back) answer(false);
            return true;
        }
        final boolean prev = k == KeyEvent.KEYCODE_DPAD_UP || k == KeyEvent.KEYCODE_DPAD_LEFT;
        final boolean next = k == KeyEvent.KEYCODE_DPAD_DOWN || k == KeyEvent.KEYCODE_DPAD_RIGHT;
        if (prev || next) {
            focus = focus < 0 ? 0 : (focus + (next ? 1 : 2)) % 3;
            invalidate();
            return true;
        }
        if (ok) { if (focus < 0) focus = 0; activate(focus); return true; }
        if (back) { if (onExit != null) onExit.run(); return true; }
        return false;
    }
}
