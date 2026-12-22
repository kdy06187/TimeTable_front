package com.example.timetable;

import android.content.Context;

import androidx.core.content.ContextCompat;

import com.example.timetable.library.FileImporter;
import com.example.timetable.library.LibraryDisk;
import com.example.timetable.library.LibraryRepository;
import com.example.timetable.library.LibraryStore;
import com.example.timetable.lms.LmsCacheStore;
import com.example.timetable.lms.LmsRepository;
import com.example.timetable.lms.LmsTokenStore;
import com.example.timetable.network.CourseApiService;
import com.example.timetable.network.RetrofitClient;
import com.example.timetable.network.ScheduleApiService;
import com.example.timetable.repository.CourseRepository;
import com.example.timetable.repository.ScheduleRepository;

import java.io.File;
import java.util.UUID;
import java.util.concurrent.Executors;
import java.util.function.Supplier;

import okhttp3.HttpUrl;

// Repository를 한곳에서 만들어 나눠 준다. 테스트는 set...ForTest로 가짜를 넣고 끝나면 reset()한다.
public final class ServiceLocator {
    private static CourseRepository courseRepository;
    private static ScheduleRepository scheduleRepository;
    private static LmsRepository lmsRepository;
    private static LibraryRepository libraryRepository;

    private ServiceLocator() {
    }

    // ViewModel 생성(메인 스레드)과 테스트 교체가 다른 스레드에서 겹쳐도 안전하도록 동기화한다.
    public static synchronized CourseRepository courseRepository() {
        if (courseRepository == null) {
            CourseApiService api = RetrofitClient.getInstance().create(CourseApiService.class);
            courseRepository = new CourseRepository(api);
        }
        return courseRepository;
    }

    public static synchronized ScheduleRepository scheduleRepository() {
        if (scheduleRepository == null) {
            ScheduleApiService api = RetrofitClient.getInstance().create(ScheduleApiService.class);
            scheduleRepository = new ScheduleRepository(api);
        }
        return scheduleRepository;
    }

    public static synchronized LmsRepository lmsRepository(Context context) {
        if (lmsRepository == null) {
            // 화면(Activity)을 붙잡아 두지 않도록 앱 전체의 Context를 쓴다.
            lmsRepository = createLmsRepository(context.getApplicationContext());
        }
        return lmsRepository;
    }

    private static LmsRepository createLmsRepository(Context appContext) {
        // 토큰 파일과 같은 폴더. 백업에서 빠진다.
        File folder = new File(appContext.getNoBackupFilesDir(), "lms");
        return new LmsRepository(
                HttpUrl.get(LmsRepository.PRODUCTION_BASE_URL),
                new LmsTokenStore(appContext),
                new LmsCacheStore(folder),
                Executors.newSingleThreadExecutor(),
                ContextCompat.getMainExecutor(appContext),
                System::currentTimeMillis);
    }

    public static synchronized LibraryRepository libraryRepository(Context context) {
        if (libraryRepository == null) {
            libraryRepository = createLibraryRepository(context.getApplicationContext());
        }
        return libraryRepository;
    }

    private static LibraryRepository createLibraryRepository(Context appContext) {
        // LMS 폴더 밖이라 연결을 해제해도 지워지지 않는다. 클라우드 백업에서는 빠진다.
        File folder = new File(appContext.getFilesDir(), "library");
        LibraryDisk disk = new LibraryDisk();
        Supplier<String> ids = () -> UUID.randomUUID().toString();
        LmsRepository lms = lmsRepository(appContext);
        return new LibraryRepository(
                new LibraryStore(folder, disk, ids, System::currentTimeMillis),
                new FileImporter(folder, disk, ids, FileImporter.MAX_FILE_BYTES),
                onLoaded -> lms.loadCachedAssignments(onLoaded::accept),
                Executors.newSingleThreadExecutor(),
                Executors.newSingleThreadExecutor(),
                ContextCompat.getMainExecutor(appContext),
                System::currentTimeMillis);
    }

    public static synchronized void setCourseRepositoryForTest(CourseRepository repository) {
        courseRepository = repository;
    }

    public static synchronized void setScheduleRepositoryForTest(ScheduleRepository repository) {
        scheduleRepository = repository;
    }

    public static synchronized void setLmsRepositoryForTest(LmsRepository repository) {
        lmsRepository = repository;
    }

    public static synchronized void setLibraryRepositoryForTest(LibraryRepository repository) {
        libraryRepository = repository;
    }

    public static synchronized void reset() {
        courseRepository = null;
        scheduleRepository = null;
        lmsRepository = null;
        libraryRepository = null;
    }
}
