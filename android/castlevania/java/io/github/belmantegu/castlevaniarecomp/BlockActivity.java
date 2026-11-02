package io.github.belmantegu.castlevaniarecomp;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.view.KeyEvent;

/**
 * Tela de bloqueio por assinatura invalida: o jogo nao abre. Minimalista (fundo liso, icone, titulo,
 * uma frase, logos dos canais e Sair); o desenho e a navegacao ficam em {@link BlockView}. Roda em
 * processo proprio (:block), para a GameActivity poder encerrar o dela sem levar esta junto.
 */
public class BlockActivity extends Activity {
    private BlockView view;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        view = new BlockView(this, SignatureGuard.currentHex(this));
        view.onOpenUrl = this::openUrl;
        view.onExit = this::quit;
        setContentView(view);
    }

    private void openUrl(String url) {
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
        } catch (RuntimeException ignored) {
            // sem navegador: nada a fazer
        }
    }

    private void quit() {
        finishAndRemoveTask();
        android.os.Process.killProcess(android.os.Process.myPid());
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent e) {
        if (view.onKey(e)) return true;
        return super.dispatchKeyEvent(e);
    }
}
