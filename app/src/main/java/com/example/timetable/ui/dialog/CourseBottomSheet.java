package com.example.timetable.ui.dialog;

import android.os.Bundle;
import android.view.View;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;
import androidx.fragment.app.FragmentManager;
import androidx.lifecycle.ViewModelProvider;

import com.example.timetable.R;
import com.example.timetable.entity.Course;
import com.example.timetable.entity.CourseTime;
import com.example.timetable.ui.ErrorMessageHost;
import com.example.timetable.ui.ErrorSnackbar;
import com.example.timetable.utils.ColorStore;
import com.example.timetable.utils.DeleteConfirmText;
import com.example.timetable.viewmodel.CourseViewModel;
import com.example.timetable.viewmodel.RequestStateViewModel;
import com.google.android.material.bottomsheet.BottomSheetDialogFragment;

public class CourseBottomSheet extends BottomSheetDialogFragment implements ErrorMessageHost {
    private static final String ARG_COURSE_ID = "course_id";

    private Long courseId;
    private Course course;
    private CourseViewModel viewModel;
    private RequestStateViewModel deleteState;
    private ColorStore colorStore;
    private AlertDialog confirmDialog;
    // 닫기를 이미 시작했으면 목록이 또 바뀌어도 다시 닫거나 알리지 않는다.
    private boolean closing;

    // 과목 객체 대신 id만 넘겨야 화면이 다시 만들어진 뒤에도 같은 과목을 찾을 수 있다.
    public static CourseBottomSheet newInstance(Long courseId) {
        CourseBottomSheet sheet = new CourseBottomSheet();
        Bundle args = new Bundle();
        // id가 없으면 넣지 않는다. 그러면 과목을 찾지 못해 조회가 끝난 뒤 시트가 닫힌다.
        if (courseId != null) args.putLong(ARG_COURSE_ID, courseId);
        sheet.setArguments(args);
        return sheet;
    }

    @Override
    public void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Bundle args = getArguments();
        if (args != null && args.containsKey(ARG_COURSE_ID)) courseId = args.getLong(ARG_COURSE_ID);
    }
    @Override
    public View onCreateView(android.view.LayoutInflater inflater, android.view.ViewGroup container, android.os.Bundle savedInstanceState) {
        return inflater.inflate(com.example.timetable.R.layout.bottom_sheet_course, container, false);
    }
    @Override
    public void onViewCreated(View view, Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        viewModel = new ViewModelProvider(requireActivity()).get(CourseViewModel.class);
        colorStore = new ColorStore(requireContext());
        TextView tvTitle = view.findViewById(R.id.tv_bs_title);
        TextView tvTimeRoom = view.findViewById(R.id.tv_bs_time_room);

        // 목록이 바뀔 때마다 과목을 다시 찾는다. 다 불러왔는데도 없으면(지워짐 등) 빈 시트 대신 닫고 알린다.
        viewModel.getAllCourses().observe(getViewLifecycleOwner(), courses -> {
            course = viewModel.getCourseById(courseId);
            if (course != null) {
                tvTitle.setText(course.getTitle());
                tvTimeRoom.setText(formatScheduleString(course) + " | " + course.getRoom());
            } else if (Boolean.TRUE.equals(viewModel.getHasLoaded().getValue())) {
                closeForMissingCourse(view);
            }
        });

        view.findViewById(R.id.btn_bs_edit).setOnClickListener(v->{
            if (course != null) {
                // 수정 시트도 시간표 화면 아래에 붙여야 오류 알림이 그 시트 위에 뜬다.
                CourseEditBottomSheet.newInstanceForEdit(course.getSemester(), course.getId())
                        .show(getParentFragmentManager(), "CourseEditBottomSheet");
            }
            dismiss();
        });
        View btnDelete = view.findViewById(R.id.btn_bs_delete);
        deleteState = new ViewModelProvider(this).get(RequestStateViewModel.class);
        deleteState.getState().observe(getViewLifecycleOwner(), state -> applyDeleteState(state, btnDelete));
        btnDelete.setOnClickListener(v->{
            if(course == null){
                dismiss();
                return;
            }
            // 연타해도 확인 창이 겹쳐 뜨지 않게 한다.
            if (isConfirmShowing()) return;
            confirmDialog = DeleteConfirmDialog.show(requireContext(),
                    DeleteConfirmText.courseTitle(),
                    DeleteConfirmText.courseMessage(course.getTitle()),
                    this::deleteCourse);
        });
    }

    // 응답은 이 시트가 아니라 진행 상태에 기록한다. 그 사이 시트가 다시 만들어져도 새 시트가 받아 닫는다.
    private void deleteCourse() {
        // 확인 창이 떠 있는 사이 시트가 닫혔을 수 있다.
        if (getView() == null || course == null) return;
        // 이미 요청 중이면 다시 보내지 않는다.
        if (deleteState.isRunning()) return;
        deleteState.start();
        ColorStore store = colorStore;
        RequestStateViewModel state = deleteState;
        Long targetId = course.getId();
        viewModel.requestDeleteCourse(targetId, deletedId -> {
            store.removeCourseColor(deletedId);
            state.succeed(null);
        }, state::fail, serverMessage -> {
            // 이미 서버에 없으면 지우려던 목적은 이뤄진 것이므로 성공처럼 닫고, 서버 문구는 닫은 뒤 알린다.
            store.removeCourseColor(targetId);
            state.succeed(CourseViewModel.notFoundMessage(serverMessage));
        });
    }

    // 요청 중에는 삭제 버튼을 잠가 같은 요청이 두 번 가지 않게 한다. 실패 알림은 오류 이벤트로 따로 뜬다.
    private void applyDeleteState(RequestStateViewModel.State state, View btnDelete) {
        switch (state) {
            case RUNNING:
                btnDelete.setEnabled(false);
                break;
            case SUCCEEDED:
                closeAfterDelete(btnDelete);
                break;
            case FAILED:
                btnDelete.setEnabled(true);
                deleteState.reset();
                break;
            default:
                btnDelete.setEnabled(true);
        }
    }

    private boolean isConfirmShowing() {
        return confirmDialog != null && confirmDialog.isShowing();
    }

    // 시트가 먼저 사라지면 확인 창이 혼자 남아 창 누수가 생긴다.
    @Override
    public void onDestroyView() {
        if (isConfirmShowing()) confirmDialog.dismiss();
        confirmDialog = null;
        super.onDestroyView();
    }

    @Override
    public void showErrorMessage(String message) {
        View view = getView();
        if (view == null) return;
        ErrorSnackbar.show(view, message, null);
    }

    // 응답·목록 갱신이 왔을 때 앱이 백그라운드일 수 있어 상태 저장 뒤에도 닫히는 방법을 쓴다.
    // 이미 닫는 중이면 다시 불려도 아무 일도 하지 않는다.
    private void closeSheet() {
        closing = true;
        if (isAdded()) dismissAllowingStateLoss();
    }

    // 삭제 요청이 끝나 사라진 경우는 삭제 결과대로 닫는다.
    // 앱이 뒤에 있다 돌아오면 목록 알림이 삭제 결과 알림보다 먼저 올 수 있어 여기서도 확인한다.
    private void closeForMissingCourse(View view) {
        if (deleteState != null && deleteState.getState().getValue() == RequestStateViewModel.State.SUCCEEDED) {
            closeAfterDelete(view);
        } else {
            closeAndNotify(view, () -> viewModel.notifyCourseNotFound(null));
        }
    }

    // 정상 삭제는 알림 없이 닫는다. 이미 없던 과목이면 닫은 뒤 서버 문구로 한 번만 알린다.
    private void closeAfterDelete(View view) {
        String notFoundMessage = deleteState.getSuccessMessage();
        if (notFoundMessage == null) {
            closeSheet();
        } else {
            closeAndNotify(view, () -> viewModel.notifyCourseNotFound(notFoundMessage));
        }
    }

    // 시트 안에 띄운 알림은 시트와 함께 사라지므로, 시트를 완전히 뺀 뒤에 알려 시간표 화면에 뜨게 한다.
    // 목록 관찰 중에 바로 빼면 안전하지 않아 다음 차례에 처리한다.
    private void closeAndNotify(View view, Runnable notify) {
        if (closing) return;
        closing = true;
        view.post(() -> {
            if (!isAdded()) return;
            FragmentManager fragmentManager = getParentFragmentManager();
            dismissAllowingStateLoss();
            fragmentManager.executePendingTransactions();
            notify.run();
        });
    }
    private String formatScheduleString(Course course) {
        if (course.getTimes() == null || course.getTimes().isEmpty()) return "일정 없음";

        String[] days = {"월", "화", "수", "목", "금"};
        StringBuilder sb = new StringBuilder();

        for (int i = 0; i < course.getTimes().size(); i++) {
            CourseTime time = course.getTimes().get(i);
            int endPeriod = time.getStartTime() + time.getEndTime() - 1;

            // 예: "월 1~2교시"
            sb.append(days[time.getDayOfWeek()]).append(" ")
                    .append(time.getStartTime()).append("~").append(endPeriod).append("교시");

            if (i < course.getTimes().size() - 1) sb.append(", ");
        }
        return sb.toString();
    }
}
