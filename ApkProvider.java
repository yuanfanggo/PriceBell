package app.price.bell;

import android.content.*;
import android.database.*;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;
import java.io.*;

public final class ApkProvider extends ContentProvider {
    static final Uri URI = Uri.parse("content://app.price.bell.updates/PriceBell.apk");
    static final String TYPE = "application/vnd.android.package-archive";
    static File file(Context c) { return new File(c.getCacheDir(), "PriceBell.apk"); }

    public boolean onCreate() { return true; }
    public String getType(Uri uri) { return URI.equals(uri) ? TYPE : null; }
    public ParcelFileDescriptor openFile(Uri uri, String mode) throws FileNotFoundException {
        if (!URI.equals(uri) || !"r".equals(mode)) throw new FileNotFoundException();
        return ParcelFileDescriptor.open(file(getContext()), ParcelFileDescriptor.MODE_READ_ONLY);
    }
    public Cursor query(Uri uri, String[] cols, String s, String[] args, String order) {
        if (!URI.equals(uri)) return null;
        if (cols == null) cols = new String[]{OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE};
        MatrixCursor cursor = new MatrixCursor(cols);
        MatrixCursor.RowBuilder row = cursor.newRow();
        for (String col : cols) {
            if (OpenableColumns.DISPLAY_NAME.equals(col)) row.add("PriceBell.apk");
            else if (OpenableColumns.SIZE.equals(col)) row.add(file(getContext()).length());
            else row.add(null);
        }
        return cursor;
    }
    public int delete(Uri u,String s,String[] args) { throw new UnsupportedOperationException(); }
    public int update(Uri u,ContentValues v,String s,String[] a) { throw new UnsupportedOperationException(); }
    public Uri insert(Uri u,ContentValues v) { throw new UnsupportedOperationException(); }
}
