package com.example.timetable.utils;

import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.ComponentName;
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
import androidx.core.content.IntentCompat;

import com.example.timetable.library.FileImporter;
import com.example.timetable.library.FileSource;
import com.example.timetable.library.LibraryException;
import com.example.timetable.library.LibraryNames;
import com.example.timetable.ui.ShareActivity;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** 자료함 파일을 다른 앱과 주고받는다. */
public final class LibraryFiles {

    // AndroidManifest의 FileProvider 이름과 같아야 한다.
    private static final String PROVIDER_SUFFIX = ".fileprovider";
    private static final String UNKNOWN_TYPE = "application/octet-stream";

    private LibraryFiles() {
    }

    /** 이 파일 하나를 읽을 권한만 주고 다른 앱으로 연다. 열 앱이 없으면 false. */
    public static boolean open(Context context, File file, String displayName) {
        Intent intent = new Intent(Intent.ACTION_VIEW)
                .setDataAndType(addressOf(context, file, displayName), typeOf(displayName))
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        return start(context, intent);
    }

    /**
     * 이 파일들을 읽을 권한만 주고, 보낼 앱을 고르는 창을 띄운다. 띄우지 못하면 false.
     *
     * @param files        하나 이상
     * @param displayNames files와 같은 순서의 이름
     */
    public static boolean share(Context context, List<File> files, List<String> displayNames) {
        ArrayList<Uri> uris = new ArrayList<>();
        List<String> types = new ArrayList<>();
        for (int i = 0; i < files.size(); i++) {
            uris.add(addressOf(context, files.get(i), displayNames.get(i)));
            types.add(typeOf(displayNames.get(i)));
        }

        Intent send = new Intent().setType(MimeTypes.common(types))
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        if (uris.size() == 1) {
            send.setAction(Intent.ACTION_SEND).putExtra(Intent.EXTRA_STREAM, uris.get(0));
        } else {
            send.setAction(Intent.ACTION_SEND_MULTIPLE)
                    .putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris);
        }
        // 읽기 권한은 EXTRA_STREAM이 아니라 ClipData에 든 주소에 붙는다.
        ClipData clips = ClipData.newRawUri(displayNames.get(0), uris.get(0));
        for (Uri uri : uris.subList(1, uris.size())) clips.addItem(new ClipData.Item(uri));
        send.setClipData(clips);
        ComponentName[] ourselves = {new ComponentName(context, ShareActivity.class)};
        Intent chooser = Intent.createChooser(send, null)
                .putExtra(Intent.EXTRA_EXCLUDE_COMPONENTS, ourselves);
        return start(context, chooser);
    }

    private static Uri addressOf(Context context, File file, String displayName) {
        // 디스크 이름은 번호라서 다른 앱에 보일 이름을 따로 넘긴다.
        return FileProvider.getUriForFile(context, context.getPackageName() + PROVIDER_SUFFIX,
                file, displayName);
    }

    private static boolean start(Context context, Intent intent) {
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

    /** 다른 앱이 공유한 주소. 어떤 앱이든 보낼 수 있으므로 형식이 틀린 값은 없는 것으로 본다. */
    public static SharedFiles<Uri> sharedIn(Intent intent) {
        return SharedFiles.choose(streamsOf(intent), clipsOf(intent));
    }

    private static List<Uri> streamsOf(Intent intent) {
        try {
            if (!Intent.ACTION_SEND_MULTIPLE.equals(intent.getAction())) {
                return Collections.singletonList(IntentCompat.getParcelableExtra(
                        intent, Intent.EXTRA_STREAM, Uri.class));
            }
            // Android 버전에 따라 다른 형식이 섞인 목록이 올 수 있어 하나씩 확인한다.
            List<?> values = IntentCompat.getParcelableArrayListExtra(
                    intent, Intent.EXTRA_STREAM, Uri.class);
            List<Uri> uris = new ArrayList<>();
            if (values == null) return uris;
            for (Object value : values) {
                if (value instanceof Uri) uris.add((Uri) value);
            }
            return uris;
        } catch (RuntimeException e) {
            // 우리 앱에 없는 클래스가 들어 있으면 값을 꺼내기만 해도 오류가 난다.
            return Collections.emptyList();
        }
    }

    private static List<Uri> clipsOf(Intent intent) {
        List<Uri> uris = new ArrayList<>();
        ClipData clips = intent.getClipData();
        if (clips == null) return uris;
        for (int i = 0; i < clips.getItemCount(); i++) uris.add(clips.getItemAt(i).getUri());
        return uris;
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
