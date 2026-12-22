package com.example.timetable.lms;

import retrofit2.Call;
import retrofit2.http.GET;

interface LmsApiService {

    /** 토큰 주인. 토큰이 맞는지 확인할 때 쓴다. */
    @GET("api/v1/users/self")
    Call<LmsDtos.User> self();
}
