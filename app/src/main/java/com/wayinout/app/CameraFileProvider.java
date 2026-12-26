package com.wayinout.app;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;

import java.io.File;
import java.io.FileNotFoundException;
import java.io.IOException;

public class CameraFileProvider extends ContentProvider {

    public static final String AUTHORITY = "com.wayinout.app.camera";

    public static Uri getCaptureUri(String fileName) {
        return new Uri.Builder()
                .scheme("content")
                .authority(AUTHORITY)
                .appendPath(fileName)
                .build();
    }

    public static File getCaptureFile(android.content.Context context, String fileName) {
        File dir = new File(context.getCacheDir(), "camera");
        if (!dir.exists()) {
            dir.mkdirs();
        }
        String safeName = new File(fileName).getName();
        return new File(dir, safeName);
    }

    @Override
    public boolean onCreate() {
        return true;
    }

    @Override
    public ParcelFileDescriptor openFile(Uri uri, String mode) throws FileNotFoundException {
        if (getContext() == null || uri == null || uri.getLastPathSegment() == null) {
            throw new FileNotFoundException("Invalid URI");
        }
        File file = getCaptureFile(getContext(), uri.getLastPathSegment());
        int pfdMode = ParcelFileDescriptor.parseMode(mode != null ? mode : "r");
        if (mode != null && mode.contains("w")) {
            try {
                if (!file.exists()) {
                    file.createNewFile();
                }
            } catch (IOException e) {
                throw new FileNotFoundException("Could not create capture file");
            }
        }
        return ParcelFileDescriptor.open(file, pfdMode);
    }

    @Override
    public String getType(Uri uri) {
        if (uri != null && uri.getLastPathSegment() != null && uri.getLastPathSegment().endsWith(".json")) {
            return "application/json";
        }
        return "image/jpeg";
    }

    @Override
    public Cursor query(Uri uri, String[] projection, String selection, String[] selectionArgs, String sortOrder) {
        if (getContext() == null || uri == null || uri.getLastPathSegment() == null) {
            return null;
        }
        File file = getCaptureFile(getContext(), uri.getLastPathSegment());
        String[] cols = projection != null ? projection : new String[]{OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE};
        MatrixCursor cursor = new MatrixCursor(cols, 1);
        Object[] row = new Object[cols.length];
        for (int i = 0; i < cols.length; i++) {
            if (OpenableColumns.DISPLAY_NAME.equals(cols[i])) {
                row[i] = file.getName();
            } else if (OpenableColumns.SIZE.equals(cols[i])) {
                row[i] = file.exists() ? file.length() : 0L;
            }
        }
        cursor.addRow(row);
        return cursor;
    }

    @Override
    public Uri insert(Uri uri, ContentValues values) {
        return null;
    }

    @Override
    public int delete(Uri uri, String selection, String[] selectionArgs) {
        return 0;
    }

    @Override
    public int update(Uri uri, ContentValues values, String selection, String[] selectionArgs) {
        return 0;
    }
}
