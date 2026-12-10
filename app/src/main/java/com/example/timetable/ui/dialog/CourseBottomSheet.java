package com.example.timetable.ui.dialog;

import android.os.Bundle;
import android.view.View;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;

import com.example.timetable.R;
import com.example.timetable.entity.Course;
import com.example.timetable.entity.CourseTime;
import com.example.timetable.ui.ErrorMessageHost;
import com.example.timetable.ui.ErrorSnackbar;
import com.example.timetable.utils.DeleteConfirmText;
import com.google.android.material.bottomsheet.BottomSheetDialogFragment;

public class CourseBottomSheet extends BottomSheetDialogFragment implements ErrorMessageHost {
    private Course course;
    private CourseActionListener listener;
    private AlertDialog confirmDialog;

    public interface CourseActionListener{
        void onEditClick(Course course);
        // 서버 응답 뒤 성공이면 onDeleted, 실패면 onFailed를 불러야 시트가 닫히거나 버튼이 다시 켜진다.
        void onDeleteClick(Course course, Runnable onDeleted, Runnable onFailed);
    }
    public void setCourseData(Course course, CourseActionListener listener){
        this.course = course;
        this.listener = listener;
    }
    @Override
    public View onCreateView(android.view.LayoutInflater inflater, android.view.ViewGroup container, android.os.Bundle savedInstanceState) {
        return inflater.inflate(com.example.timetable.R.layout.bottom_sheet_course, container, false);
    }
    @Override
    public void onViewCreated(View view, Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        TextView tvTitle = view.findViewById(R.id.tv_bs_title);
        TextView tvTimeRoom = view.findViewById(R.id.tv_bs_time_room);

        if(course != null){
            tvTitle.setText(course.getTitle());

            String scheduleText = formatScheduleString(course) + " | " + course.getRoom();
            tvTimeRoom.setText(scheduleText);
        }
        view.findViewById(R.id.btn_bs_edit).setOnClickListener(v->{
            if(listener != null && course != null){
                listener.onEditClick(course);
            }
            dismiss();
        });
        View btnDelete = view.findViewById(R.id.btn_bs_delete);
        btnDelete.setOnClickListener(v->{
            if(listener == null || course == null){
                dismiss();
                return;
            }
            // 연타해도 확인 창이 겹쳐 뜨지 않게 한다.
            if (isConfirmShowing()) return;
            confirmDialog = DeleteConfirmDialog.show(requireContext(),
                    DeleteConfirmText.courseTitle(),
                    DeleteConfirmText.courseMessage(course.getTitle()),
                    () -> deleteCourse(btnDelete));
        });
    }

    private void deleteCourse(View btnDelete) {
        // 확인 창이 떠 있는 사이 시트가 닫혔을 수 있다.
        if (getView() == null || listener == null || course == null) return;
        // 이미 요청 중이면 다시 보내지 않는다.
        if (!btnDelete.isEnabled()) return;
        // 응답이 올 때까지 다시 누를 수 없게 잠근다.
        btnDelete.setEnabled(false);
        listener.onDeleteClick(course, this::closeAfterDelete, () -> {
            if (getView() != null) btnDelete.setEnabled(true);
        });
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

    // 응답이 왔을 때 앱이 백그라운드일 수 있어 상태 저장 뒤에도 닫히는 방법을 쓴다.
    private void closeAfterDelete() {
        if (isAdded()) dismissAllowingStateLoss();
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
