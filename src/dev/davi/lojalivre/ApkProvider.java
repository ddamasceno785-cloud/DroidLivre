package dev.davi.lojalivre;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.database.Cursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;

import java.io.File;
import java.io.FileNotFoundException;

/**
 * Serve, somente leitura, os APKs ja baixados e verificados (SHA-256) que
 * ficam em cache/apks, para o instalador do celular abrir via content://.
 * Sem AndroidX/FileProvider: provider proprio, exportado=false e com
 * grantUriPermissions, entao so quem recebe a permissao temporaria da
 * intent (o instalador do sistema) consegue ler o arquivo.
 */
public class ApkProvider extends ContentProvider {
    public static final String AUTHORITY = "dev.davi.lojalivre.apks";

    public static Uri uriFor(String apkName) {
        return new Uri.Builder()
                .scheme("content")
                .authority(AUTHORITY)
                .appendPath(apkName)
                .build();
    }

    @Override public boolean onCreate() { return true; }

    @Override
    public ParcelFileDescriptor openFile(Uri uri, String mode) throws FileNotFoundException {
        if (!"r".equals(mode)) throw new FileNotFoundException("somente leitura");
        String name = uri.getLastPathSegment();
        if (name == null || name.contains("/") || name.contains("..")
                || !name.endsWith(".apk")) {
            throw new FileNotFoundException("arquivo invalido");
        }
        File dir = new File(getContext().getCacheDir(), "apks");
        File file = new File(dir, name);
        try {
            // o caminho real precisa continuar dentro de cache/apks
            if (!file.getCanonicalPath().startsWith(dir.getCanonicalPath() + File.separator)) {
                throw new FileNotFoundException("fora da pasta de APKs");
            }
        } catch (java.io.IOException e) {
            throw new FileNotFoundException(e.getMessage());
        }
        if (!file.isFile()) throw new FileNotFoundException(name);
        return ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY);
    }

    @Override public String getType(Uri uri) {
        return "application/vnd.android.package-archive";
    }

    @Override public Cursor query(Uri uri, String[] p, String s, String[] a, String o) {
        return null;
    }
    @Override public Uri insert(Uri uri, ContentValues values) { return null; }
    @Override public int delete(Uri uri, String s, String[] a) { return 0; }
    @Override public int update(Uri uri, ContentValues v, String s, String[] a) { return 0; }
}
