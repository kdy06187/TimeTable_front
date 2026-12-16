# TimeTable & Calendar (v1.2)

## 프로젝트 소개
- 안드로이드 권장 아키텍처인 **MVVM 패턴**을 기반으로 설계하고, Canvas API를 활용한 자체 캘린더 렌더링과 라이트/다크 모드 지원, 비동기 데이터 흐름 및 오류 복구(비관적 갱신)에 집중한 시간표 및 일정 관리 애플리케이션 (v1.2)

## Tech Stack
| 분류 | 기술 스택 | 비고 |
| :--- | :--- | :--- |
| **Language** | Java 11 | `compileSdk 36`, `minSdk 24`, `targetSdk 36` |
| **Architecture** | MVVM | UI(Fragment) - ViewModel - Repository 계층 분리, `ServiceLocator` 의존성 공급 |
| **Network** | Retrofit 2.12.0, OkHttp 4.12.1, Gson | REST API 통신, 디버그 빌드 한정 Logging Interceptor, `ApiErrorParser` |
| **UI Components** | Canvas API, BottomSheetDialog, Custom View, RecyclerView, RelativeLayout, TabLayout | 라이트/다크 모드(`values`/`values-night`), 시스템 바 여백(inset) 대응 |
| **Data Binding** | LiveData | 데이터 변경에 따른 UI 자동 갱신 (Observer 패턴) 및 `Event` 단발성 알림 |
| **Testing** | JUnit 4, OkHttp MockWebServer 4.12.1, Espresso | 순수 계산/ViewModel/Repository 단위 테스트 및 화면 테스트 |

---

##  핵심 기술 (Core Features & Engineering)

### 1.  Canvas 기반 커스텀 캘린더 (CustomCalendarView)
- 캘린더 UI를  직접 설계 및 구현
* **동적 그리드 및 렌더링 :** 화면 크기(`onSizeChanged`)에 맞춰 `cellWidth`와 `cellHeight`를 계산하고, Canvas에 직접 선과 날짜, 요일 헤더를 렌더링
* **터치 이벤트 :** 사용자의 터치 이벤트(`MotionEvent`) 좌표(X, Y)를 나눗셈과 나머지 연산을 통해 바둑판 그리드 상의 특정 날짜로 정확히 매핑
* **연속 일정 바 렌더링 :** 일정이 여러 주에 걸쳐 있을 경우, 주차별로 바(Bar)를 분리하고 둥근 모서리(`drawRoundRect`)와 텍스트를 정밀하게 계산
* **오늘 날짜 표시 (v1.2) :** 오늘 날짜 칸의 테두리를 강조하고 날짜 숫자에 동그라미를 그리며, 날짜·시각·시간대 변경 시 자동으로 갱신

### 2. 지능형 일정 필터링 및 UX 최적화
다중 날짜 범위(Range)에 걸친 일정을 완벽하게 처리하기 위한 알고리즘과 UX
* **Range 수학 필터링:** 단순히 시작일을 비교하는 것을 넘어, `compareTo` 문자열 비교 연산을 활용해 터치한 날짜가 일정의 시작일과 종료일 사이에 존재하는지 판별하는 O(N) 필터링 로직을 구현
* **상황별 시간 표기법 (Smart Time Display):** 며칠에 걸친 일정을 조회할 때, 유저가 터치한 날짜가 시작일인지, 중간일인지, 종료일인지 계산하여 `"09:00 ~"`, `"종일"`, `"~ 18:00"` 등으로 다르게 표기하는 디테일한 UX를 구현

### 3.  효율적인 화면 전환 및 상태 관리 (SSOT 패턴)
보일러플레이트 코드와 메모리 낭비를 줄이는 현대적인 안드로이드 상태 관리 아키텍처를 도입
* **One UI, Two Modes:** `ScheduleAddFragment` 하나로 **[새 일정 생성]**과 **[기존 일정 수정]**을 모두 처리하는 팩토리 메서드(`newInstance`) 패턴을 적용하여, UI 코드 중복을 100% 제거
* **SSOT (Single Source of Truth) 지향:** 프래그먼트 간 이동 시 무거운 객체 직렬화(Serializable/Parcelable)를 피하기 위해 보따리(Bundle)에는 가벼운 `ID`만 넘기고, 새 화면이 뷰모델(ViewModel)에서 직접 원본 객체를 조회하도록 설계

### 4.  MVVM 패턴 및 DTO/Domain Model 완벽 분리
화면 렌더링 성능을 저하시키는 데이터 파싱(Parsing) 병목을 해결하기 위해 클린 아키텍처 원칙을 적용
* **역할 분리:** 서버 통신을 위한 택배 상자(`ScheduleResponseDto`, `ScheduleCreateRequestDto`)와 안드로이드 UI가 그리기 편한 순수 모델(`Schedule`)을  분리
* **성능 최적화:** `onDraw`가 초당 60번씩 호출될 때마다 문자열을 자르는 연산을 방지하기 위해, ViewModel 레이어에서 서버 응답을 받을 때 단 1회만 파싱(연, 월, 일 정수 추출)을 수행하도록 파이프라인을 구축

### 4. 주요 모듈 상세 (Module Details)

| 모듈명 | 구현 상세 | 주요 소스 |
| :--- | :--- | :--- |
| **TimetableFragment** | `RelativeLayout` 내 동적 뷰 생성을 통한 10교시 시간표 그리드 배치. 이러닝 과목 별도 리스트 렌더링, 교시 시각 표시·설정(`PeriodTimeBottomSheet`), 과목별 기기 색상 저장(`ColorPalette`·`ColorStore`·`PaletteColors`). | `TimetableFragment.java` |
| **CalendarFragment** | 커스텀 캘린더(`CustomCalendarView`·오늘 날짜 표시) 및 달 넘김 바 계산(`CalendarBarLayout`) 연동, 학기 기간 설정(`SemesterPeriodFragment`) 연동, 날짜 선택 시 `BottomSheetDialog`의 하루 타임라인(`TimelineLayout`·`DayTimeline`·`DailyClassFinder`)으로 수업+일정·종일 줄·겹침 나란히 배치 제공. | `CalendarFragment.java` |
| **SemesterPeriodFragment** | 과목이 있는 학기별 개강일·종강일을 한 화면 목록에서 `DatePicker`로 설정·삭제하고 휴대폰 안(`SemesterPeriodStore`)에만 저장. 기간 겹침·순서 검증(`SemesterPeriod`). | `SemesterPeriodFragment.java` |
| **GpaFragment** | 순수 계산 클래스 `GpaCalculator`를 활용한 실시간 GPA 및 취득 학점 계산, 성적 `"미입력"` 상태 지원, 졸업 학점 기기 설정(`GraduationCredits`·`GraduationCreditsStore`). | `GpaFragment.java` |
| **ScheduleAddFragment** | `newInstance` 팩토리 메서드로 생성/수정 모드를 단일 프래그먼트에서 처리, 일정 겹침 안내(`ScheduleOverlap`) 및 새 일정 기본 1시간 설정(`ScheduleDefaultTime`). | `ScheduleAddFragment.java` |


---

## 📱 주요 화면 및 워크플로우

### **시간표** 
![시간표](img/Main.png)
- 사용한 기술 및 구현한 기능
    - ```Relative Layout```과 ```LinearLayout```을 활용하여 시간표 UI 배치, 그리드와 각 과목 블럭 레이아웃을 배치할 Layout 분리
    - 상단 바 + 버튼 클릭 시 과목 추가 ```BottomSheetDialog``` 호출

        ![일정추가](img/timetable.png)

    - 과목 클릭 시 해당 과목 정보와 주요 버튼을 표시하는 ```BottomSheetDialog``` 호출

        ![과목 정보](img/timetable%20(2).png)

    - 과목 수정 시 기존 다이얼로그에서 과목 정보 불러오고 일부 텍스트 변경

        ![일정수정](img/timetable%20(3).png)

### **학점계산기** 
![학점게산기](img/grade.png)
- 사용한 기술 및 구현한 기능
    - ```Tab Layout```과 ```Recycler View``` 등을 이용한 UI 배치
    -  ```Tab Layout```의 각 탭과 ```Recycler View``` 에 들어갈 각 과목 레이아웃 동적 배치
    - 학기 탭 변경 시 해당 학기 과목 불러오기
    - 성적 정보 수정 시 서버 응답 확인 후 반영(비관적 갱신) 및 `"미입력"` 상태·졸업 학점 설정 지원


### **메인 캘린더 뷰** 
![캘린더](img/calendar%20(1).png)

- 사용한 기술과 구현한 기능

    - **커스텀 렌더링과 일정 바** : 월별 이동, 오늘 날짜 표시(테두리·숫자 동그라미), 주말 컬러 디테일 적용, 달이 넘어가는 연속 일정 바(Bar) 표시
        - ![캘린더](img/calendar%20(4).png)
    - **학기 기간 설정 (v1.2) :** 캘린더 상단 설정 버튼에서 학기별 개강일·종강일을 `DatePicker`로 입력·수정·삭제(휴대폰에만 저장, 학기 기간 겹침 저장 차단)
    - **하루 타임라인 (v1.2) :** 날짜를 누르면 하루 타임라인 바텀 시트에 그날의 수업(설정된 학기 기간·교시 시각 반영)과 일정을 시간 위치에 맞춰 함께 표시, 여러 날·하루 전체 일정은 상단 종일 줄에 모으고 동시간대 겹치는 블록은 나란히 배치
    - **일정 작성/수정 폼 :** 특정 날짜 및 +버튼 클릭 시 호출되며 DatePicker 및 TimePicker 연동, 시작일과 종료일의 논리적 오류를 자동으로 교정
        - ![캘린더](img/calendar%20(2).png)
        - ![캘린더](img/calendar%20(5).png)
        - ![캘린더](img/calendar%20(6).png)  
        
    - **일정 관리 다이얼로그:** 바텀 시트 내 일정 터치 시 메뉴 제공
        - ![캘린더](img/calendar%20(7).png)  

## 주요 트러블슈팅 및 아키텍처 결정 (Troubleshooting)

### 1. 동일한 날짜의 일정 겹침 문제 해결
- **문제** : 같은 날짜에 일정이 여러 개 등록될 경우, 캘린더 화면에서 모든 일정이 같은 Y좌표에 그려져 겹쳐 보이는 현상이 발생
- **해결**: 달력의 31일을 인덱스로 하는 정수 배열을 만들어 각 날짜별로 일정이 몇 개 쌓였는지 기록하고, 이 값을 바탕으로 Y좌표를 계산해 일정이 겹치지 않고 아래로 쌓이도록 구현


### 2. 파라미터 과부하 및 객체 직렬화 딜레마
* **상황:** 달력에서 일정을 클릭하여 '수정 화면'으로 넘어갈 때, 기존 데이터를 세팅하기 위해 `Bundle`에 제목, 시작 시간, 종료 시간, 메모 등을 일일이 담아서 넘겼지만 파라미터가 5개가 넘어가자 코드 가독성 저하
* **해결 (SSOT 패턴 도입):** `Schedule` 객체 전체를 `Serializable`이나 `Parcelable`로 직렬화하여 넘기는 방법 대신 SSOT를 ViewModel로 단일화. 화면 간 이동 시 ```Bundle```에는 `Schedule` 객체의 **ID**만 전달하고, 수정 화면 프래그먼트가 열릴 때 ViewModel에서 ID를 기반으로 최신 원본 객체를 직접 찾아오도록 설계
* **결과:** 화면 전환 코드가 극도로 간결해졌으며, 데이터의 무결성(수정 중 다른 곳에서 원본이 바뀌어도 항상 최신 상태 유지)을 완벽하게 확보

###  3. 여러 일정 필터링
* **상황:** 특정 날짜를 터치했을 때 바텀 시트에 그날의 일정을 보여줘야 하지만 초기에는 단순히 `터치한 날짜 == 일정 시작일` 조건으로 필터링
* **해결:** 복잡한 `Date` 객체 변환 대신, ISO 8601 포맷("YYYY-MM-DD")의 특성을 살려 **`compareTo`를 활용한 문자열 대소 비교**를 통해`(터치 날짜 >= 시작일) && (터치 날짜 <= 종료일)`이라는 수학적 범위를 조건으로 설정
* **결과:** 연산 비용이 가장 적은 문자열 비교만으로 다중 날짜에 걸친 연속 일정을 필터링 

---

## 실행 방법

### 1. 개발 환경
- Android Studio 및 Gradle (JDK 11)
- Android SDK: `compileSdk 36`, `minSdk 24`, `targetSdk 36`

### 2. 서버 연결 및 네트워크 보안 설정
- `app/src/main/res/xml/network_security_config.xml`에서 기본 평문 HTTP 통신을 차단(`cleartextTrafficPermitted="false"`)하고, 안드로이드 에뮬레이터에서 로컬 PC 서버로 접속하는 `10.0.2.2`만 예외로 허용합니다.
- 먼저 로컬에서 백엔드 서버(`127.0.0.1:8080`)를 기동한 뒤, Android Studio에서 에뮬레이터로 `app` 모듈을 실행합니다.

### 3. 단위 테스트 실행
```powershell
.\gradlew.bat testDebugUnitTest
```

---

## 폴더 구조

```text
timetable-front/
├─ app/
│  ├─ build.gradle.kts                             # 앱 의존성 및 SDK 설정 (Java 11, OkHttp, Retrofit 등)
│  └─ src/
│     ├─ main/
│     │  ├─ java/com/example/timetable/
│     │  │  ├─ ServiceLocator.java                 # Repository 공급 및 테스트 교체 지점
│     │  │  ├─ adapter/                            # RecyclerView 어댑터 (GpaCourseAdapter)
│     │  │  ├─ dto/                                # API 요청·응답·오류 DTO
│     │  │  ├─ entity/                             # 앱 도메인 모델 (Course, Schedule 등)
│     │  │  ├─ network/                            # Retrofit API 서비스, ApiError, ApiErrorParser
│     │  │  ├─ repository/                         # 서버 통신 및 오류 매핑 계층
│     │  │  ├─ ui/                                 # MainActivity, fragment/, dialog/, widget/
│     │  │  ├─ utils/                              # CustomCalendarView, CalendarBarLayout, GpaCalculator,
│     │  │  │                                      # ColorPalette, PaletteColors, ScheduleOverlap,
│     │  │  │                                      # SemesterPeriodStore, DailyClassFinder, DayTimeline 등 순수 계산·저장 유틸
│     │  │  └─ viewmodel/                          # CourseViewModel, ScheduleViewModel, RequestStateViewModel, Event
│     │  └─ res/
│     │     └─ xml/network_security_config.xml     # 평문 HTTP 제한(10.0.2.2 예외)
│     └─ test/java/com/example/timetable/          # JVM 단위 테스트
└─ img/                                            # README 화면 예시 이미지
```



