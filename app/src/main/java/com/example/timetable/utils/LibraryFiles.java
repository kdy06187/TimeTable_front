package com.example.timetable.utils;

import android.content.ActivityNotFoundException;
import android.content.ContentResolver;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ProviderInfo;
import android.content.res.AssetFileDescriptor;
import android.database.Cursor;
import android.net.Uri;
import android.os.CancellationSignal;
import android.provider.OpenableColumns;
import android.webkit.MimeTypeMap;

import androidx.core.content.FileProvider;

import com.example.timetable.library.FileImporter;
import com.example.timetable.library.FileSource;
import com.example.timetable.library.LibraryException;
import com.example.timetable.library.LibraryNames;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;

/** 자료함 파일을 다른 앱과 주고받는다. */
public final class LibraryFiles {

    // AndroidManifest의 FileProvider 이름과 같아야 한다.
    private static final String PROVIDER_SUFFIX = ".fileprovider";
    private static final String UNKNOWN_TYPE = "application/octet-stream";

    private LibraryFiles() {
    }

    /** 이 파일 하나를 읽을 권한만 주고 다른 앱으로 연다. 열 앱이 없으면 false. */
    public static boolean open(Context context, File file, String displayName) {
        // 디스크 이름은 번호라서 다른 앱에 보일 이름을 따로 넘긴다.
        Uri uri = FileProvider.getUriForFile(context, context.getPackageName() + PROVIDER_SUFFIX,
                file, displayName);
        Intent intent = new Intent(Intent.ACTION_VIEW)
                .setDataAndType(uri, typeOf(displayName))
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        try {
            context.startActivity(intent);
            return true;
        } catch (ActivityNotFoundException e) {
            return false;
        }
    }

    private static String typeOf(String fileName) {
        String type = MimeTypeMap.getSingleton()
                .getMimeTypeFromExtension(LibraryNames.plainExtensionOf(fileName));
        return type == null ? UNKNOWN_TYPE : type;
    }

    /** 다른 앱이 준 주소를 자료함에 넣을 파일로 바꾼다. 읽는 것은 복사할 때 한다. */
    public static FileSource sourceOf(Context context, Uri uri) {
        return new UriSource(context.getApplicationContext(), uri);
    }

    private static final class UriSource implements FileSource {
        private final Context context;
        private final Uri uri;
        private final CancellationSignal signal = new CancellationSignal();

        UriSource(Context context, Uri uri) {
            this.context = context;
            this.uri = uri;
        }

        @Override
        public String name() {
            requireAllowed();
            ContentResolver resolver = context.getContentResolver();
            String[] columns = {OpenableColumns.DISPLAY_NAME};
            try (Cursor cursor = resolver.query(uri, columns, null, null, null, signal)) {
                if (cursor == null || !cursor.moveToFirst()) return null;
                int column = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                return column < 0 ? null : cursor.getString(column);
            }
        }

        @Override
        public InputStream open() throws IOException {
            requireAllowed();
            AssetFileDescriptor file =
                    context.getContentResolver().openAssetFileDescriptor(uri, "r", signal);
            if (file == null) throw new IOException("내용을 주지 않았습니다");
            return file.createInputStream();
        }

        @Override
        public void cancel() {
            signal.cancel();
        }

        private void requireAllowed() {
            boolean allowed = FileImporter.isAllowedAddress(
                    uri.getScheme(), uri.getAuthority(), this::isOurs);
            if (!allowed) throw new LibraryException(LibraryException.Reason.NOT_ALLOWED);
        }

        private boolean isOurs(String authority) {
            ProviderInfo provider = context.getPackageManager()
                    .resolveContentProvider(authority, 0);
            return provider != null && context.getPackageName().equals(provider.packageName);
        }
    }
}
