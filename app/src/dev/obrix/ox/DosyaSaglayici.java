package dev.obrix.ox;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;

import java.io.File;
import java.io.FileNotFoundException;

/**
 * İndirilen dosyaları içerik URI'si ile paylaşmak için küçük sağlayıcı
 * (androidx FileProvider yerine kendi sınıfımız — ek bağımlılık yok).
 *
 * content://dev.obrix.ox.dosya/indirilen/<ad>
 */
public class DosyaSaglayici extends ContentProvider {

    public static final String YETKI = "dev.obrix.ox.dosya";

    public static Uri uri(File f) {
        return new Uri.Builder().scheme("content").authority(YETKI)
                .appendPath("indirilen").appendPath(f.getName()).build();
    }

    private File dosya(Uri uri) {
        String ad = uri.getLastPathSegment();
        if (ad == null || ad.contains("/") || ad.contains("..")) return null;
        File d = getContext().getExternalFilesDir(android.os.Environment.DIRECTORY_DOWNLOADS);
        if (d == null) return null;
        return new File(d, ad);
    }

    @Override
    public boolean onCreate() {
        return true;
    }

    @Override
    public ParcelFileDescriptor openFile(Uri uri, String mod) throws FileNotFoundException {
        File f = dosya(uri);
        if (f == null || !f.exists()) throw new FileNotFoundException(String.valueOf(uri));
        return ParcelFileDescriptor.open(f, ParcelFileDescriptor.MODE_READ_ONLY);
    }

    @Override
    public Cursor query(Uri uri, String[] projection, String selection, String[] selectionArgs, String sortOrder) {
        File f = dosya(uri);
        if (f == null) return null;
        MatrixCursor c = new MatrixCursor(new String[]{OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE});
        c.addRow(new Object[]{f.getName(), f.length()});
        return c;
    }

    @Override
    public String getType(Uri uri) {
        String ad = uri.getLastPathSegment();
        if (ad == null) return null;
        if (ad.toLowerCase().endsWith(".apk")) return "application/vnd.android.package-archive";
        return "application/octet-stream";
    }

    @Override
    public Uri insert(Uri uri, ContentValues values) {
        return null;
    }

    @Override
    public int delete(Uri uri, String selection, String[] selectionArgs) {
        File f = dosya(uri);
        return (f != null && f.delete()) ? 1 : 0;
    }

    @Override
    public int update(Uri uri, ContentValues values, String selection, String[] selectionArgs) {
        return 0;
    }
}
