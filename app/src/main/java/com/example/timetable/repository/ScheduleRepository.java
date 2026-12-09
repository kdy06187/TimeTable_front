package com.example.timetable.repository;

import com.example.timetable.dto.ScheduleCreateRequestDto;
import com.example.timetable.dto.ScheduleResponseDto;
import com.example.timetable.entity.Schedule;
import com.example.timetable.mapper.ScheduleMapper;
import com.example.timetable.network.ApiError;
import com.example.timetable.network.ApiErrorParser;
import com.example.timetable.network.ScheduleApiService;

import java.util.List;

import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

// 테스트에서 가짜 하위 클래스로 바꿔 끼우므로 클래스·메서드를 final로 만들지 않는다.
public class ScheduleRepository {
    private final ScheduleApiService apiService;

    public ScheduleRepository(ScheduleApiService apiService) {
        this.apiService = apiService;
    }

    public void createSchedule(ScheduleCreateRequestDto request, final DataCallback<ScheduleResponseDto> callback) {
        apiService.createCourse(request).enqueue(new Callback<ScheduleResponseDto>() {
            @Override
            public void onResponse(Call<ScheduleResponseDto> call, Response<ScheduleResponseDto> response) {
                deliverBody(response, callback);
            }

            @Override
            public void onFailure(Call<ScheduleResponseDto> call, Throwable t) {
                callback.onFailure(ApiErrorParser.fromThrowable(t));
            }
        });
    }

    public void fetchSchedule(final DataCallback<List<Schedule>> callback) {
        apiService.getSchedules().enqueue(new Callback<List<ScheduleResponseDto>>() {
            @Override
            public void onResponse(Call<List<ScheduleResponseDto>> call, Response<List<ScheduleResponseDto>> response) {
                if (response.isSuccessful() && response.body() != null) {
                    List<Schedule> entityList = ScheduleMapper.toEntityList(response.body());
                    callback.onSuccess(entityList);
                } else {
                    callback.onFailure(ApiErrorParser.fromResponse(response));
                }
            }

            @Override
            public void onFailure(Call<List<ScheduleResponseDto>> call, Throwable t) {
                callback.onFailure(ApiErrorParser.fromThrowable(t));
            }
        });
    }

    public void updateSchedule(Long id, ScheduleCreateRequestDto dto, final ActionCallback callback) {
        apiService.updateSchedule(id, dto).enqueue(new Callback<Void>() {
            @Override
            public void onResponse(Call<Void> call, Response<Void> response) {
                if (response.isSuccessful()) {
                    callback.onSuccess();
                } else {
                    callback.onFailure(ApiErrorParser.fromResponse(response));
                }
            }

            @Override
            public void onFailure(Call<Void> call, Throwable t) {
                callback.onFailure(ApiErrorParser.fromThrowable(t));
            }
        });
    }

    public void deleteSchedule(Long id, final ActionCallback callback) {
        apiService.deleteSchedule(id).enqueue(new Callback<Void>() {
            @Override
            public void onResponse(Call<Void> call, Response<Void> response) {
                if (response.isSuccessful()) {
                    callback.onSuccess();
                } else {
                    callback.onFailure(ApiErrorParser.fromResponse(response));
                }
            }

            @Override
            public void onFailure(Call<Void> call, Throwable t) {
                callback.onFailure(ApiErrorParser.fromThrowable(t));
            }
        });
    }

    // 성공 코드여도 본문이 비어 있으면 화면에 넣을 데이터가 없으므로 실패로 다룬다.
    private static <T> void deliverBody(Response<T> response, DataCallback<T> callback) {
        if (!response.isSuccessful()) {
            callback.onFailure(ApiErrorParser.fromResponse(response));
            return;
        }
        T body = response.body();
        if (body == null) {
            callback.onFailure(ApiErrorParser.emptyBody());
        } else {
            callback.onSuccess(body);
        }
    }

    public interface DataCallback<T> {
        void onSuccess(T data);
        void onFailure(ApiError error);
    }

    public interface ActionCallback {
        void onSuccess();
        void onFailure(ApiError error);
    }
}
