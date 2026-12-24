package dev.davi.lojalivre;

import android.content.pm.PackageManager;

import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.lang.reflect.Method;

import rikka.shizuku.Shizuku;

/**
 * Instalador nativo via Shizuku: copia o APK para /data/local/tmp e roda
 * "pm install -r -t" como shell (uid 2000). Nunca usa o instalador do sistema.
 */
public class ShizukuInstaller {
    private static final int REQUEST_CODE = 0x1010;

    public interface PermissionCallback { void onResult(boolean granted); }

    public static boolean isAvailable() {
        try { return Shizuku.pingBinder(); } catch (Throwable t) { return false; }
    }

    public static boolean hasPermission() {
        try { return Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED; }
        catch (Throwable t) { return false; }
    }

    public static String statusText() {
        if (!isAvailable()) return "Shizuku não está ativo. Abra o Shizuku e inicie o serviço.";
        if (!hasPermission()) return "Shizuku ativo, aguardando permissão para a DroidLivre.";
        return "Shizuku ativo e autorizado. Instalação direta liberada.";
    }

    public static void requestPermission(final PermissionCallback callback) {
        if (!isAvailable()) { callback.onResult(false); return; }
        if (hasPermission()) { callback.onResult(true); return; }
        final Shizuku.OnRequestPermissionResultListener[] holder =
                new Shizuku.OnRequestPermissionResultListener[1];
        holder[0] = new Shizuku.OnRequestPermissionResultListener() {
            @Override public void onRequestPermissionResult(int requestCode, int grantResult) {
                if (requestCode != REQUEST_CODE) return;
                Shizuku.removeRequestPermissionResultListener(holder[0]);
                callback.onResult(grantResult == PackageManager.PERMISSION_GRANTED);
            }
        };
        Shizuku.addRequestPermissionResultListener(holder[0]);
        try {
            Shizuku.requestPermission(REQUEST_CODE);
        } catch (Throwable t) {
            Shizuku.removeRequestPermissionResultListener(holder[0]);
            callback.onResult(false);
        }
    }

    /** Bloqueante: chamar fora da thread principal. Devolve null em sucesso ou a mensagem de erro. */
    public static String install(File apk) {
        String tmpPath = "/data/local/tmp/lojalivre-" + apk.getName();
        try {
            Process copy = newProcess(new String[]{"sh", "-c", "cat > " + tmpPath});
            try (InputStream in = new FileInputStream(apk);
                 OutputStream out = copy.getOutputStream()) {
                byte[] buf = new byte[65536];
                int n;
                while ((n = in.read(buf)) >= 0) out.write(buf, 0, n);
            }
            String copyErr = readAll(copy.getErrorStream());
            int copyExit = copy.waitFor();
            if (copyExit != 0) return "Falha ao copiar APK via Shizuku: " + copyErr.trim();

            Process install = newProcess(new String[]{"pm", "install", "-r", "-t", tmpPath});
            String out = readAll(install.getInputStream());
            String err = readAll(install.getErrorStream());
            int exit = install.waitFor();
            String combined = (out + err).trim();
            if (exit == 0 && combined.contains("Success")) return null;
            return combined.isEmpty() ? "pm install falhou (código " + exit + ")" : combined;
        } catch (Throwable t) {
            return "Erro no instalador Shizuku: " + t.getClass().getSimpleName()
                    + (t.getMessage() != null ? " " + t.getMessage() : "");
        } finally {
            try { newProcess(new String[]{"rm", "-f", tmpPath}).waitFor(); }
            catch (Throwable ignored) { }
        }
    }

    private static String readAll(InputStream in) throws Exception {
        java.io.ByteArrayOutputStream bos = new java.io.ByteArrayOutputStream();
        byte[] buf = new byte[4096];
        int n;
        while ((n = in.read(buf)) >= 0) bos.write(buf, 0, n);
        return bos.toString("UTF-8");
    }

    /** Shizuku.newProcess é privado na API pública; acesso por reflexão. */
    private static Process newProcess(String[] cmd) throws Exception {
        Method m = Shizuku.class.getDeclaredMethod("newProcess",
                String[].class, String[].class, String.class);
        m.setAccessible(true);
        return (Process) m.invoke(null, cmd, null, null);
    }
}
