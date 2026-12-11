package com.kkai.mobile;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;

import java.io.File;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.util.regex.Pattern;

/** Gives only a temporarily authorized installer read access to a verified APK. */
public final class UpdateProvider extends ContentProvider {
    static final String APK_MIME = "application/vnd.android.package-archive";
    private static final Pattern VERIFIED_NAME = Pattern.compile("update-[0-9a-f]{64}\\.apk");
    private static final String[] COLUMNS = {OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE};

    static File cacheDirectory(Context context) throws IOException {
        File cache = context.getCacheDir().getCanonicalFile();
        File directory = new File(cache, "kkai-updates");
        if (!directory.equals(directory.getCanonicalFile())) throw new IOException("更新缓存路径无效。");
        return directory;
    }

    static Uri uriFor(Context context, File file) throws IOException {
        verifyFile(context, file.getCanonicalFile(), file.getName());
        return new Uri.Builder().scheme("content").authority(authority(context)).appendPath(file.getName()).build();
    }

    @Override
    public boolean onCreate() {
        return true;
    }

    @Override
    public String getType(Uri uri) {
        // Android may ask for the type before granting access to the file.
        return APK_MIME;
    }

    @Override
    public Cursor query(Uri uri, String[] projection, String selection,
                        String[] selectionArgs, String sortOrder) {
        String[] columns = projection == null ? COLUMNS : projection;
        MatrixCursor cursor = new MatrixCursor(columns, 1);
        File file;
        try {
            file = findFile(uri);
        } catch (FileNotFoundException missing) {
            return cursor;
        }
        Object[] values = new Object[columns.length];
        for (int i = 0; i < columns.length; i++) {
            if (OpenableColumns.DISPLAY_NAME.equals(columns[i])) values[i] = file.getName();
            else if (OpenableColumns.SIZE.equals(columns[i])) values[i] = file.length();
        }
        cursor.addRow(values);
        return cursor;
    }

    @Override
    public ParcelFileDescriptor openFile(Uri uri, String mode) throws FileNotFoundException {
        if (!"r".equals(mode)) throw new FileNotFoundException("Update APKs are read-only");
        return ParcelFileDescriptor.open(findFile(uri), ParcelFileDescriptor.MODE_READ_ONLY);
    }

    @Override
    public Uri insert(Uri uri, ContentValues values) {
        throw new UnsupportedOperationException("Update APKs are read-only");
    }

    @Override
    public int delete(Uri uri, String selection, String[] selectionArgs) {
        throw new UnsupportedOperationException("Update APKs are read-only");
    }

    @Override
    public int update(Uri uri, ContentValues values, String selection, String[] selectionArgs) {
        throw new UnsupportedOperationException("Update APKs are read-only");
    }

    private File findFile(Uri uri) throws FileNotFoundException {
        Context context = getContext();
        String name = uri.getLastPathSegment();
        if (context == null || !"content".equals(uri.getScheme()) || !authority(context).equals(uri.getAuthority())
                || name == null || !VERIFIED_NAME.matcher(name).matches()
                || !("/" + name).equals(uri.getEncodedPath()) || uri.getEncodedQuery() != null
                || uri.getEncodedFragment() != null) {
            throw new FileNotFoundException("Invalid update file");
        }
        try {
            File file = new File(cacheDirectory(context), name);
            verifyFile(context, file, name);
            return file;
        } catch (IOException invalid) {
            throw new FileNotFoundException("Update file is unavailable");
        }
    }

    private static void verifyFile(Context context, File file, String name) throws IOException {
        File expected = new File(cacheDirectory(context), name);
        if (!VERIFIED_NAME.matcher(name).matches() || !expected.equals(file)
                || !expected.equals(file.getCanonicalFile()) || !file.isFile() || file.length() < 1) {
            throw new FileNotFoundException("已验证的 APK 不存在。");
        }
    }

    private static String authority(Context context) {
        return context.getPackageName() + ".updates";
    }
}
