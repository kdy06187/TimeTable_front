package com.example.timetable.viewmodel;

import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModel;

import com.example.timetable.ServiceLocator;
import com.example.timetable.dto.ScheduleCreateRequestDto;
import com.example.timetable.dto.ScheduleResponseDto;
import com.example.timetable.entity.Schedule;
import com.example.timetable.mapper.ScheduleMapper;
import com.example.timetable.network.ApiError;
import com.example.timetable.repository.ScheduleRepository;

import com.example.timetable.utils.CalendarMonth;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;

public class ScheduleViewModel extends ViewModel {
    private final MutableLiveData<List<Schedule>> allSchedules = new MutableLiveData<>(new ArrayList<>());
    private final MutableLiveData<Event<String>> errorEvent = new MutableLiveData<>();
    // 목록이 처음부터 빈 리스트라서, "아직 못 불러옴"과 "불러왔는데 0개"를 이 값으로 구분한다.
    private final MutableLiveData<Boolean> hasLoaded = new MutableLiveData<>(false);
    // 목록 조회 응답을 기다리는 중인지. 그동안은 같은 조회를 또 보내지 않는다.
    private boolean fetching;
    private final ScheduleRepository repository;
    // 캘린더 탭에 보이던 달. 탭을 바꿔 화면이 새로 만들어져도 유지된다.
    private CalendarMonth displayedMonth = currentMonth();

    // ViewModelProvider 기본 팩토리가 부르는 생성자
    public ScheduleViewModel() {
        this(ServiceLocator.scheduleRepository());
    }

    // 테스트에서 가짜 Repository를 넣을 때 쓰는 생성자
    public ScheduleViewModel(ScheduleRepository repository) {
        this.repository = repository;
        getSchedulesFromServer();
    }

    public MutableLiveData<List<Schedule>> getAllSchedules(){
        return allSchedules;
    }

    public LiveData<Event<String>> getErrorEvent() {
        return errorEvent;
    }

    public LiveData<Boolean> getHasLoaded() {
        return hasLoaded;
    }

    // 수정하려던 일정이 목록에 없을 때(이미 지워짐 등) 화면에 알린다.
    public void notifyScheduleNotFound() {
        errorEvent.setValue(new Event<>("일정을 찾을 수 없습니다."));
    }

    // 수정하려던 일정의 시작·종료 시각을 읽을 수 없을 때 화면에 알린다.
    public void notifyScheduleTimeUnreadable() {
        errorEvent.setValue(new Event<>("일정 시간을 불러오지 못했습니다."));
    }

    public CalendarMonth getDisplayedMonth() {
        return displayedMonth;
    }

    public void setDisplayedMonth(CalendarMonth month) {
        if (month != null) displayedMonth = month;
    }

    private static CalendarMonth currentMonth() {
        Calendar today = Calendar.getInstance();
        return new CalendarMonth(today.get(Calendar.YEAR), today.get(Calendar.MONTH) + 1);
    }

    public void setAllSchedules(List<Schedule> schedules){
        allSchedules.setValue(schedules);
    }

    public void requestCreateSchedule(ScheduleCreateRequestDto requestdto) {
        requestCreateSchedule(requestdto, null);
    }

    public void requestCreateSchedule(ScheduleCreateRequestDto requestdto, SuccessListener<Schedule> onCreated) {
        requestCreateSchedule(requestdto, onCreated, null);
    }

    // 목록을 바꾸기 전에 알려 주어, 달력이 다시 그려질 때 성공 후 처리(예: 색 저장)가 이미 끝나 있게 한다.
    // onFailure는 오류 알림을 보낸 뒤 불린다(입력 화면이 버튼을 다시 켜는 용도).
    public void requestCreateSchedule(ScheduleCreateRequestDto requestdto, SuccessListener<Schedule> onCreated,
                                      Runnable onFailure) {
        repository.createSchedule(requestdto, new ScheduleRepository.DataCallback<ScheduleResponseDto>() {
            @Override
            public void onSuccess(ScheduleResponseDto dto) {
                Schedule created = ScheduleMapper.toEntity(dto);
                if (onCreated != null) onCreated.onSuccess(created);
                List<Schedule> newList = copyOfSchedules();
                newList.add(created);
                allSchedules.setValue(newList);
                refetchIfNotLoaded();
            }

            @Override
            public void onFailure(ApiError error) {
                handleFailure(error);
                runIfPresent(onFailure);
            }
        });
    }

    public void getSchedulesFromServer(){
        // 응답이 요청 호출 안에서 바로 올 수도 있어 보내기 전에 표시한다.
        fetching = true;
        repository.fetchSchedule(new ScheduleRepository.DataCallback<List<Schedule>>(){
            @Override
            public void onSuccess(List<Schedule> entityList){
                fetching = false;
                // 목록 관찰자가 불릴 때 이미 true여야 하므로 목록보다 먼저 바꾼다.
                hasLoaded.setValue(true);
                setAllSchedules(entityList);
            }

            // 다시 불러오기가 또 실패해도 재조회하지 않는다(무한 반복 방지).
            @Override
            public void onFailure(ApiError error){
                fetching = false;
                publishError(error);
            }
        });
    }

    public void requestUpdateSchedule(Long id, ScheduleCreateRequestDto dto){
        requestUpdateSchedule(id, dto, null);
    }

    public void requestUpdateSchedule(Long id, ScheduleCreateRequestDto dto, SuccessListener<Long> onUpdated){
        requestUpdateSchedule(id, dto, onUpdated, null);
    }

    public void requestUpdateSchedule(Long id, ScheduleCreateRequestDto dto, SuccessListener<Long> onUpdated,
                                      Runnable onFailure){
        repository.updateSchedule(id, dto, new ScheduleRepository.DataCallback<ScheduleResponseDto>(){
            // 서버가 다듬어 돌려준 값(예: 시각 형식)으로 목록을 바꿔야 다음 조회 결과와 같아진다.
            @Override
            public void onSuccess(ScheduleResponseDto response){
                Schedule updated = ScheduleMapper.toEntity(response);
                if (onUpdated != null) onUpdated.onSuccess(id);
                List<Schedule> newList = copyOfSchedules();
                for (int i = 0; i < newList.size(); i++) {
                    if (newList.get(i).getId().equals(id)) {
                        newList.set(i, updated);
                        allSchedules.setValue(newList);
                        break;
                    }
                }
            }

            @Override
            public void onFailure(ApiError error){
                handleFailure(error);
                runIfPresent(onFailure);
            }
        });
    }

    public void requestDeleteSchedule(Long id){
        requestDeleteSchedule(id, null);
    }

    public void requestDeleteSchedule(Long id, SuccessListener<Long> onDeleted){
        requestDeleteSchedule(id, onDeleted, null);
    }

    public void requestDeleteSchedule(Long id, SuccessListener<Long> onDeleted, Runnable onFailure){
        repository.deleteSchedule(id, new ScheduleRepository.ActionCallback(){
            @Override
            public void onSuccess(){
                if (onDeleted != null) onDeleted.onSuccess(id);
                List<Schedule> newList = copyOfSchedules();
                if (newList.removeIf(s -> s.getId().equals(id))) {
                    allSchedules.setValue(newList);
                }
                refetchIfNotLoaded();
            }

            @Override
            public void onFailure(ApiError error){
                handleFailure(error);
                runIfPresent(onFailure);
            }
        });
    }

    public Schedule getScheduleById(Long id){
        List<Schedule> list = allSchedules.getValue();
        if(list != null){
            for(Schedule s : list){
                if(s.getId().equals(id)) return s;
            }
        }
        return null;
    }

    // 실패를 화면 알림으로 보내고, 대상이 이미 사라진 경우에만 목록을 한 번 다시 불러온다.
    // 그 밖의 실패는 목록을 그대로 둔다.
    void handleFailure(ApiError error) {
        publishError(error);
        if (error.isNotFound()) {
            getSchedulesFromServer();
        }
    }

    // 첫 조회가 실패했으면 지금 목록은 서버 전체가 아니라 이번에 바꾼 것만 담고 있다.
    // 한 번 다시 불러와야 빈 목록 안내가 실제 목록 기준으로 보인다. 조회 중이면 그 응답을 기다린다.
    // 화면을 다시 열 때도 이것을 불러, 이미 불러온 목록은 다시 조회하지 않는다.
    public void refetchIfNotLoaded() {
        if (fetching || Boolean.TRUE.equals(hasLoaded.getValue())) return;
        getSchedulesFromServer();
    }

    private static void runIfPresent(Runnable action) {
        if (action != null) action.run();
    }

    private void publishError(ApiError error) {
        errorEvent.setValue(new Event<>(error.getMessage()));
    }

    // LiveData가 들고 있는 리스트를 직접 고치면 관찰자가 변경을 놓칠 수 있어 항상 복사본을 고친다.
    private List<Schedule> copyOfSchedules() {
        List<Schedule> current = allSchedules.getValue();
        return current == null ? new ArrayList<>() : new ArrayList<>(current);
    }
}
