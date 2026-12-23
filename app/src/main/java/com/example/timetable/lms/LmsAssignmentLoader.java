package com.example.timetable.lms;

import java.io.IOException;
import java.text.ParseException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import okhttp3.HttpUrl;
import retrofit2.Call;
import retrofit2.Response;

/** 여러 쪽으로 나뉘어 오는 과목, 과제, 공지, 학습 목록을 끝까지 받는다. 한 쪽이라도 실패하면 전체가 실패다. */
final class LmsAssignmentLoader {

    private static final int MAX_PAGES = 20;

    private interface PageRequest<T> {
        Call<List<T>> create(HttpUrl page);
    }

    private final LmsApiService api;
    private final LmsUrls urls;
    private final LmsCallGuard guard;
    private final LmsMapper mapper;

    LmsAssignmentLoader(LmsApiService api, LmsUrls urls, LmsCallGuard guard) {
        this.api = api;
        this.urls = urls;
        this.guard = guard;
        this.mapper = new LmsMapper(urls);
    }

    List<LmsModels.Course> loadCourses(long startNumber) throws IOException, ParseException {
        return LmsMapper.toCourses(loadAllPages(urls.activeCourses(), api::courses, startNumber));
    }

    List<LmsModels.Assignment> loadAssignments(long courseId, long startNumber)
            throws IOException, ParseException {
        return mapper.toAssignments(
                loadAllPages(urls.assignments(courseId), api::assignments, startNumber));
    }

    List<LmsModels.Notice> loadNotices(long courseId, long startNumber)
            throws IOException, ParseException {
        return mapper.toNotices(
                loadAllPages(urls.notices(courseId), api::notices, startNumber));
    }

    List<LmsModels.Module> loadModules(long courseId, long startNumber)
            throws IOException, ParseException {
        return LmsMapper.toModules(
                loadAllPages(urls.modules(courseId), api::modules, startNumber));
    }

    private <T> List<T> loadAllPages(HttpUrl firstPage, PageRequest<T> request, long startNumber)
            throws IOException {
        List<T> items = new ArrayList<>();
        Set<HttpUrl> visited = new HashSet<>();
        HttpUrl page = firstPage;
        while (page != null) {
            boolean repeated = !visited.add(page);
            if (repeated || visited.size() > MAX_PAGES) {
                throw new LmsResponses.RejectedException(LmsError.Kind.BAD_RESPONSE);
            }
            Response<List<T>> response = guard.execute(request.create(page), startNumber);
            items.addAll(LmsResponses.bodyOf(response, false));
            // 빈 쪽 뒤에도 자료가 더 있을 수 있어, 끝인지는 다음 쪽 주소로만 판단한다.
            page = urls.nextPage(response.headers().values("Link"));
        }
        return items;
    }
}
