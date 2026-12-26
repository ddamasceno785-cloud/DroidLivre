package dev.davi.lojalivre;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInstaller;
import android.widget.Toast;

/** Resultado da instalacao por sessao (PackageInstaller): quando o
 *  Android pede confirmacao do usuario, abre a tela dele; sucesso e
 *  falha viram aviso. Nunca fecha a loja. */
public class SessionInstallReceiver extends BroadcastReceiver {
    public static final String ACTION = "dev.davi.lojalivre.SESSION_INSTALL";

    @Override public void onReceive(Context context, Intent intent) {
        try {
            int status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS,
                    PackageInstaller.STATUS_FAILURE);
            if (status == PackageInstaller.STATUS_PENDING_USER_ACTION) {
                Intent confirm = intent.getParcelableExtra(Intent.EXTRA_INTENT);
                if (confirm != null) {
                    confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                    context.startActivity(confirm);
                }
            } else if (status == PackageInstaller.STATUS_SUCCESS) {
                Toast.makeText(context, "App instalado pela sessão do Android",
                        Toast.LENGTH_LONG).show();
            } else {
                String msg = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE);
                Toast.makeText(context, "Sessão do Android não instalou"
                        + (msg != null && !msg.isEmpty() ? ": " + msg : "")
                        + ". Tente outro instalador.", Toast.LENGTH_LONG).show();
            }
        } catch (Throwable ignored) { }
    }
}
