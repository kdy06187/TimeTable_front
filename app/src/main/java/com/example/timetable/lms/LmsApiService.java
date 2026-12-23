package com.example.timetable.lms;

import java.util.List;

import okhttp3.HttpUrl;
import retrofit2.Call;
import retrofit2.http.GET;
import retrofit2.http.Url;

interface LmsApiService {

    /** 토큰 주인. 토큰이 맞는지 확인할 때 쓴다. */
    @GET("api/v1/users/self")
    Call<LmsDtos.User> self();

    // 다음 쪽 주소는 LMS가 통째로 주므로 첫 쪽도 완성된 주소로 받는다.
    @GET
    Call<List<LmsDtos.Course>> courses(@Url HttpUrl page);

    @GET
    Call<List<LmsDtos.Assignment>> assignments(@Url HttpUrl page);

    @GET
    Call<List<LmsDtos.Notice>> notices(@Url HttpUrl page);

    @GET
    Call<List<LmsDtos.Module>> modules(@Url HttpUrl page);
}
