package com.example.timetable.viewmodel;

import android.widget.Toast;

import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModel;


import com.example.timetable.dto.CourseCreateRequestDto;
import com.example.timetable.dto.CourseResponseDto;
import com.example.timetable.dto.ScheduleCreateRequestDto;
import com.example.timetable.dto.ScheduleResponseDto;
import com.example.timetable.entity.Course;
import com.example.timetable.entity.Schedule;

import com.example.timetable.mapper.ScheduleMapper;
import com.example.timetable.network.CourseApiService;
import com.example.timetable.network.RetrofitClient;
import com.example.timetable.network.ScheduleApiService;
import com.example.timetable.repository.CourseRepository;
import com.example.timetable.repository.ScheduleRepository;

import java.util.ArrayList;
import java.util.List;

public class ScheduleViewModel extends ViewModel {
    private final MutableLiveData<List<Schedule>> allSchedules = new MutableLiveData<>(new ArrayList<>());
    private ScheduleRepository repository;

    private ScheduleMapper mapper;

    public ScheduleViewModel() {
        ScheduleApiService apiService = RetrofitClient.getInstance().create(ScheduleApiService.class);
        repository = new ScheduleRepository(apiService);
        // 초기 로드
        getSchedulesFromServer();
    }
    public MutableLiveData<List<Schedule>> getAllSchedules(){
        return allSchedules;
    }

    public void setAllSchedules(List<Schedule> schedules){
        allSchedules.setValue(schedules);
    }

    // 과목 생성 POST
    public void requestCreateSchedule(ScheduleCreateRequestDto requestdto) {
        repository.createSchedule(requestdto, new ScheduleRepository.DataCallback<ScheduleResponseDto>() {
            @Override
            public void onSuccess(ScheduleResponseDto dto) {
                Schedule newSchedule = mapper.toEntity(dto);
                List<Schedule> currentList = allSchedules.getValue();
                if (currentList != null) {
                    currentList.add(newSchedule);
                    allSchedules.setValue(currentList); // LiveData 업데이트
                }

            }
            @Override
            public void onFailure(String message) {
            }
        });
    }
    //과목 로드 GET
    public void getSchedulesFromServer(){
        repository.fetchSchedule(new ScheduleRepository.DataCallback<List<Schedule>>(){
            @Override
            public void onSuccess(List<Schedule> entityList){
                setAllSchedules(entityList);
            }
            @Override
            public void onFailure(String message){

            }
        });
    }

    // 과목 수정 PATCH
    public void requestUpdateSchedule(Long id,ScheduleCreateRequestDto dto){
        repository.updateSchedule(id,dto,new ScheduleRepository.ActionCallback(){
            Schedule schedule = mapper.toEntity(id,dto);
            @Override
            public void onSuccess(){
                // 서버에서 수정 성공 시 뷰 모델의 리스트 업데이트
                List<Schedule> currentList = allSchedules.getValue();
                if(currentList != null){
                    for(int i = 0; i < currentList.size(); i++){
                        if(currentList.get(i).getId().equals(id)){
                            currentList.set(i, schedule); // 수정된 과목으로 교체
                            allSchedules.setValue(currentList); // LiveData 업데이트
                            break;
                        }
                    }
                }
            }
            @Override
            public void onFailure(String message){

            }
        });
    }

    // 과목 삭제 DELETE
    public void requestDeleteSchedule(Long id){
        repository.deleteSchedule(id, new ScheduleRepository.ActionCallback(){
            @Override
            public void onSuccess(){
                // 서버에서 삭제 성공 시 뷰 모델의 리스트 업데이트
                List<Schedule> currentList = allSchedules.getValue();
                if(currentList != null){
                    for(int i = 0; i < currentList.size(); i++){
                        if(currentList.get(i).getId().equals(id)){
                            currentList.remove(i); // 해당 과목 제거
                            allSchedules.setValue(currentList); // LiveData 업데이트
                            break;
                        }
                    }
                }
            }
            @Override
            public void onFailure(String message){

            }
        });
    }

    // 과목 검색
    public Schedule getScheduleById(Long id){
        List<Schedule> list = allSchedules.getValue();
        if(list != null){
            for(Schedule s : list){
                if(s.getId().equals(id)) return s;
            }
        }
        return null;
    }
}
