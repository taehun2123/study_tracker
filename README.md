# 순공 교도소

AI 감시관이 지켜보는 순공 타이머 Android 앱입니다. 사용자가 공부를 시작하면 타이머, 카메라 기반 집중 감지, 감시관 경고 영상, 공부 기록 저장, AI 피드백, 조직 랭킹 기능이 함께 동작합니다.

## 프로젝트 배경

일반적인 공부 타이머는 앱이 켜져 있는 시간만 기록하고, 사용자가 실제로 집중했는지는 판단하지 못합니다. 이 프로젝트는 다음 문제를 해결하기 위해 기획되었습니다.

- 타이머 실행 시간과 실제 순공 시간의 차이
- 자리 이탈, 졸림, 화면 이탈 같은 집중 저하 상황 감지 부재
- 공부 종료 후 기록 분석과 피드백 부족
- 개인 기록 중심 앱의 동기부여 한계

`순공 교도소`는 공부 타이머에 CameraX, ML Kit, TensorFlow Lite, Room, Firestore, Mistral API, Kakao Local API를 결합해 실제 집중 상태를 기록하고, 집중 이탈 시 감시관 영상으로 긴장감을 주는 앱입니다.

## 주요 기능

- Google OAuth2 로그인
- 홈 내부 개인/달력/조직 탭, 날짜별 순공 시간 및 점수 달력, 조직 생성 및 랭킹 화면
- Kakao Local API 기반 부산대 주변 공부 장소 검색
- 하단 아이콘 네비게이션 기반 홈/장소찾기/공부 시작/내 정보/설정 이동
- 순공 타이머 및 공부 결과 저장
- CameraX 카메라 프리뷰와 ML Kit 얼굴 감지
- TensorFlow Lite `focus_classifier.tflite` 기반 집중 상태 보조 분류
- 카메라 권한 허용 시 얼굴 없음, 졸림, 고개 이탈, 다중 얼굴 감지
- 카메라 권한 거부 시 일반 타이머 + 랜덤 순찰 이벤트
- 방 배경 mp4 전체화면 재생
- 집중 이탈 시 감시관 mp4 2개 중 랜덤 재생
- 공부 종료 후 변명타임 및 Mistral AI 피드백
- Room DB 기반 오프라인 우선 날짜별 기록 저장
- Firebase Firestore 기반 비동기 기록 동기화 및 조직 랭킹 저장/조회
- 결과 공유 Intent, 영상 선택 Intent, 방해금지 설정 Intent 연동

## 화면 흐름

```text
LoginActivity
  -> MainActivity
      -> HomeFragment
          -> PersonalRecordFragment
          -> CalendarRecordFragment
          -> RankingFragment (조직)
      -> StudyPlaceFragment (장소찾기)
      -> SettingsFragment
  -> StudyActivity
      -> ResultActivity
          -> FeedbackActivity
              -> FeedbackResultActivity
```

## 시스템 아키텍처

```mermaid
flowchart TD
    User["사용자"] --> Login["LoginActivity"]
    Login --> Main["MainActivity + ViewPager2"]
    Main --> Home["HomeFragment"]
    Home --> Records["PersonalRecordFragment"]
    Home --> Calendar["CalendarRecordFragment / 월별 공부 기록"]
    Home --> Ranking["RankingFragment / 조직"]
    Main --> Places["StudyPlaceFragment / 주변 공부 장소"]
    Main --> Settings["SettingsFragment"]
    Main --> Study["StudyActivity"]

    Study --> Timer["Coroutine Timer"]
    Study --> Video["TextureView + MediaPlayer"]
    Study --> Camera["CameraX Preview + ImageAnalysis"]
    Camera --> MLKit["ML Kit Face Detection"]
    MLKit --> TFLite["TensorFlow Lite FocusClassifier"]
    TFLite --> Tracker["FocusStateTracker"]
    Tracker --> Warning["Warden Warning Video"]
    Tracker --> Result["ResultActivity"]

    Result --> Feedback["FeedbackActivity"]
    Feedback --> Mistral["Mistral API"]
    Mistral --> FeedbackResult["FeedbackResultActivity"]

    Study --> Repo["AppRepository"]
    Result --> Repo
    Feedback --> Repo
    Repo --> Room["Room DB"]
    Repo --> Firestore["Firebase Firestore"]
```

## 프로젝트 파일 구조

```text
app/src/main/java/kr/ac/pusan/sw_term
├── LoginActivity.kt
├── MainActivity.kt
├── StudyActivity.kt
├── ResultActivity.kt
├── FeedbackActivity.kt
├── FeedbackResultActivity.kt
├── SettingActivity.kt
├── api
│   ├── ApiClient.kt
│   ├── ApiModels.kt
│   └── ApiServices.kt
├── data
│   ├── AppDao.kt
│   ├── AppDatabase.kt
│   ├── AppRepository.kt
│   ├── Entities.kt
│   └── FirebaseRankingDataSource.kt
├── domain
│   ├── FocusClassifier.kt
│   ├── FocusStateTracker.kt
│   ├── PatrolScheduler.kt
│   └── StudyCalculator.kt
└── ui
    ├── HomeFragment.kt
    ├── CalendarRecordFragment.kt
    ├── MainPagerAdapter.kt
    ├── PersonalRecordFragment.kt
    ├── RankingAdapter.kt
    ├── RankingFragment.kt
    ├── RecordAdapter.kt
    ├── SettingsFragment.kt
    ├── StudyPlaceFragment.kt
    └── Ui.kt
```

```text
app/src/main/res
├── drawable          하단바 아이콘, 런처 배경
├── font              Pretendard ExtraLight, Light, Regular
├── menu              하단 네비게이션 메뉴
├── raw               방 배경/감시관 mp4
└── values            색상, 테마, 문자열
```

## 핵심 모듈 설명

| 파일 | 역할 |
|---|---|
| `StudyActivity.kt` | 전체화면 공부 모드, 타이머, 영상 전환, 카메라 분석, 경고 처리 |
| `FocusClassifier.kt` | ML Kit 얼굴 결과와 TFLite 모델을 이용한 집중 상태 분류 |
| `FocusStateTracker.kt` | 얼굴 미감지, 졸림, 고개 이탈, 순찰 이벤트의 시간 기준 판정 |
| `PatrolScheduler.kt` | 카메라 권한 거부 모드에서 3~7분 랜덤 순찰 이벤트 생성 |
| `StudyCalculator.kt` | 순공 시간, 집중 점수, 랭킹 점수 계산 |
| `AppRepository.kt` | DB, API, 설정 URI, 피드백, 랭킹 데이터의 단일 진입점 |
| `FirebaseRankingDataSource.kt` | Firestore 사용자/조직/세션 비동기 동기화 및 조직 랭킹 조회 |
| `StudyPlaceFragment.kt` | Kakao Local API로 부산대 주변 공부 장소 검색 및 카카오맵 상세 페이지 연결 |
| `SettingsFragment.kt` | mp4 선택, 미리보기, 방해금지 권한, 공유 테스트 |

## 리소스

| 리소스 | 설명 |
|---|---|
| `app/src/main/assets/focus_classifier.tflite` | 집중/졸림/이탈 상태 분류 TFLite 모델 |
| `app/src/main/res/raw/warning_teacher_v2_idle_3s.mp4` | 교도관이 등장하지 않는 방 배경 영상 |
| `app/src/main/res/raw/warning_teacher_v2_vertical_face_center.mp4` | 감시관 등장 경고 영상 1 |
| `app/src/main/res/raw/warning_teacher_0625_vertical_follow.mp4` | 감시관 등장 경고 영상 2 |

감시관 영상은 YouTube 스트리밍이 아니라 앱 내부 mp4 리소스 또는 사용자가 설정 화면에서 선택한 로컬 mp4만 재생합니다.

## 요구조건 체크리스트

| 평가 항목 | 구현 상태 | 구현 내용 |
|---|---:|---|
| Activity 3개 이상 | 완료 | Login, Main, Study, Result, Feedback, FeedbackResult, Setting |
| Intent 데이터 전달 | 완료 | userId, groupId, sessionId, focusScore, warningCount 전달 |
| Coroutine | 완료 | 타이머, DB 저장, API 호출, 순찰 스케줄러 |
| 다운로드 매니저 | 완료 | Retrofit, Glide 의존성 포함 |
| Jetpack 3개 이상 | 완료 | RecyclerView, Fragment, ViewPager2, DrawerLayout 의존성, Room, Lifecycle |
| 외부 APP 연동 | 완료 | 영상 선택기, 결과 공유 Intent, 방해금지 설정 Intent |
| DB | 완료 | Room 로컬 DB, Firestore 외부 DB |
| API | 완료 | Google OAuth2, Mistral API, Kakao Local API |
| 머신러닝 | 완료 | CameraX + ML Kit + TensorFlow Lite |
| 심미성 | 진행 | Apple/Toss 스타일 색상, Pretendard 폰트, 아이콘 하단바, 전체화면 영상 |
| 안정성 | 진행 | 권한 거부 fallback, API 실패 fallback, mp4 기본 리소스 fallback |

## 집중 감지 기준

| 상황 | 기준 | 처리 |
|---|---|---|
| 얼굴 미감지 | 10초 이상 | 경고 영상 출력 |
| 눈 감음 | 5초 이상 | 졸림 경고 |
| 고개 이탈 | 7초 이상 | 딴짓 경고 |
| 다중 얼굴/카메라 가림 | 5초 이상 | 경고 처리 |
| 경고 후 미복귀 | 15초 | 세션 종료 |
| 카메라 권한 거부 | 3~7분 랜덤 | 순찰 이벤트 발생 |

## 점수 계산

```text
순공 시간 = 전체 공부 시간 - 집중 이탈 시간 - 미복귀 시간 + AI 인정 시간
```

```text
집중 점수 =
100
- 얼굴 미감지 횟수 * 10
- 졸림 감지 횟수 * 7
- 고개 이탈 횟수 * 5
- 감시관 출동 횟수 * 8
+ 연속 집중 보너스
```

```text
랭킹 점수 = 순공 시간(분) * 0.7 + 집중 점수 * 0.3
```

## 환경 설정

`.env.example`을 참고해 `.env` 또는 `local.properties`에 값을 설정합니다. 실제 키 파일은 커밋하지 않습니다.

```env
MISTRAL_API_KEY=
# 기존 설정 호환: MISTRAL_API_KEY가 비어 있으면 GEMINI_API_KEY 값을 Mistral 키로 사용
GEMINI_API_KEY=
FIREBASE_API_KEY=
FIREBASE_APP_ID=
FIREBASE_PROJECT_ID=
KAKAO_REST_API_KEY=
GOOGLE_ANDROID_CLIENT_ID=
```

키가 비어 있어도 앱은 fallback으로 동작합니다.

- Mistral API 키 없음: 로컬 템플릿 피드백 사용
- Firebase 설정 없음: Room 기반 본인 기록/조직 정보로 동작
- Kakao REST API 키 없음: 주변 공부 장소 화면에서 키 설정 안내 표시
- Google OAuth 실패: 로그인 재시도 필요

## Google OAuth2 디지털 지문

Google Cloud Console의 Android OAuth Client에는 다음 정보가 필요합니다.

```text
Package name: kr.ac.pusan.sw_term
SHA-1: .env.example의 GOOGLE_DEBUG_SHA1 참고
SHA-256: .env.example의 GOOGLE_DEBUG_SHA256 참고
```

필요 시 직접 추출:

```bash
keytool -keystore ~/.android/debug.keystore -list -v
```

기본 debug keystore 비밀번호는 일반적으로 `android`입니다.

## 빌드 및 테스트

```bash
./gradlew app:assembleDebug
```

```bash
./gradlew app:testDebugUnitTest
```

현재 확인된 빌드 상태:

- `app:assembleDebug` 성공
- Google Sign-In deprecated 경고, Java 8 target 경고 등은 존재하지만 빌드 실패는 아님

## 안정성 fallback

| 실패 상황 | 처리 |
|---|---|
| 카메라 권한 거부 | 일반 타이머 + 랜덤 순찰 모드 |
| 방해금지 권한 없음 | 앱 내부 집중 모드만 유지 |
| Mistral API 실패 또는 응답 파싱 실패 | 로컬 템플릿 피드백 |
| Firebase 설정 없음 | 로컬 Room 조직 및 본인 랭킹 표시 |
| 감시관 mp4 미선택 | 앱 번들 기본 감시관 mp4 2개 중 랜덤 |
| 방 배경 mp4 미선택 | 앱 번들 기본 방 배경 mp4 |

## Git

원격 저장소:

```text
https://github.com/taehun2123/study_tracker.git
```

기본 브랜치:

```text
main
```

## 주의사항

- `.env`, `local.properties`, `.DS_Store`, build 산출물은 `.gitignore`로 제외합니다.
- 앱은 YouTube 영상을 직접 재생하지 않습니다.
- 감시관 영상은 제출/배포 시 저작권 문제가 없는 자체 제작 또는 사용 허가된 mp4를 사용해야 합니다.
- `SettingActivity`는 이전 구조 호환용으로 남아 있고, 실제 메인 설정 흐름은 `SettingsFragment`가 담당합니다.
