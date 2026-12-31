# docs/PHASE1_PLAN.md

lumenvid Phase 1 설계 및 기술 스택 계획
(Android 8.0 API 26 ~ 최신 Phone/Table트)

## 1. 기술 스택 및 선택 근거

### 1.1 언어
- **Kotlin 2.x + KSP** (주 언어). Java는 상호 운용이 꼭 필요한 경우에만 최소 사용.
- 근거: 모던 Android 개발 표준, Null Safety, 코루틴/Flow로 비동기 처리 용이, KSP 기반 컴파일 시 코드 생성으로 유지보수성과 빌드 성능 우수.

### 1.2 최소 / 타겟 SDK
- `minSdk 26` (Android 8.0). `compileSdk`/`targetSdk`는 Phase 2에서 최신 안정 버전(35/36) 기준으로 확정.
- 근거: API 26은 멀티윈도우/PIP 기초를 지원하며, 최신 기기 커버리지와 Google Play 요구사항을 함께 만족.

### 1.3 UI
- **Jetpack Compose + Material 3**.
- 근거: 선언형 UI로 전화기/태블릿 반응형 분기(Compose Material 3 Adaptive의 ListDetailPaneScaffold 등) 구현이 쉬움. 뷰 시스템보다 유지보수·안정성 우수, 태블릿 대화면 대응에 유리.

### 1.4 아키텍처
- Clean Architecture + **멀티 모듈**.
- 모듈 구성:
  - `:app`
  - `:core:common`, `:core:designsystem`, `:core:di`, `:core:network`, `:core:database`
  - `:domain`
  - `:data`
  - `:feature:auth`, `:feature:channel`, `:feature:playlist`, `:feature:player`, `:feature:search`, `:feature:settings`, `:feature:home`
- 근거: 관심사 분리, 모듈 간 독립적 빌드/테스트, 전화기·태블릿 공유 코드, 장기 유지보수 및 안정성.

### 1.5 DI
- **Hilt**.
- 근거: Google 공식 DI, 컴포넌트 수명 주기 관리 용이, 테스트용 모킹 간편.

### 1.6 내비게이션
- **Jetpack Compose Navigation**.
- 근거: Compose와 자연스럽게 연동, 전화기/태블릿 화면 분기 처리 용이.

### 1.7 로컬 데이터
- **Room DB** (프로필, 동영상, 재생목록, 시청 기록, A-B 마커, 설정).
- **Preferences DataStore** (경량 프로필 설정: 선호 품질, 재생 속도, PIN, 테마).
- 근거: Room은 관계형 정형 데이터, DataStore는 키-값 경량 설정. 프로필별 완전 분리 설계(2절).

### 1.8 네트워크
- **Retrofit + OkHttp + Kotlin Serialization**.
- 근거: YouTube Data API v3 호출, 인터셉터로 인증/캐시 처리, 직렬화 성능 및 타입 안정성.

### 1.9 YouTube 연동
- **YouTube Data API v3** (메타데이터/검색/채널/재생목록).
- **임베디드 플레이어(WebView iframe 또는 공식 임베디드 경로)** (재생).
- 근거: API v3는 공식 메타데이터 경로, 임베디드 플레이어 정책 준수. Android YouTube Player API는 폐기/제한 대상이라 배제.

### 1.10 테스트
- JUnit4 + Robolectric + MockK (단위/통합), Compose Test + Espresso (UI).
- 근거: CI 환경(Android Emulator 없음)에서 Robolectric으로 JVM 테스트 가능, UI 테스트는 Compose 기반. JUnit4로 단순화해 CI 안정성 확보.

### 1.11 CI/CD
- **GitHub Actions** (Debug APK 빌드 검증).
- 근거: 라즈베리파이 5에 Gradle/에뮬레이터/Android Studio 설치 불가(AGENTS.md). GitHub Actions에서만 APK 빌드 및 디버그 APK 아티팩트 업로드.

### 1.12 보안
- API 키, OAuth 클라이언트 시크릿, `.env`는 커밋 금지. GitHub Actions 시크릿/로컬 `.env`만 사용.

## 2. 프로필별 완전 독립 데이터 구조(Room + DataStore)

### 2.1 설계 원칙
- 모든 데이터에 `profile_id`(PK, UUID)를 외래키로 둠.
- 프로필 전환 시 현재 활성 프로필 ID만 바꿔 저장소 쿼리 범위를 한정.
- 프로필 간 데이터 누수/혼용을 원천 차단.

### 2.2 Room 엔티티(예시)

| 엔티티 | 주요 필드 | 프로필 격리 방식 |
|--------|-----------|-----------------|
| `Profile` | id(PK, UUID), name, created_at, pin_hash, is_active | 프로필 자체가 루트 |
| `Video` | id, profile_id(FK), youtube_video_id, title, ... | `profile_id`로 필터 |
| `Playlist` | id, profile_id(FK), name, ... | `profile_id`로 필터 |
| `PlaylistItem` | playlist_id, video_id, position | playlist를 경유해 프로필 격리 |
| `WatchHistory` | id, profile_id(FK), youtube_video_id, watched_at | `profile_id`로 필터 |
| `AbLoopMarker` | id, profile_id(FK), youtube_video_id, start_sec, end_sec | `profile_id`로 필터 |
| `AppSetting` | id, profile_id(FK), key, value | `profile_id`로 필터 |

모든 DAO는 `WHERE profile_id = :currentProfileId`로 질의. Repository가 활성 프로필 ID를 주입.

### 2.3 DataStore(경량 설정)
- 단일 Preferences DataStore 인스턴스 사용. 키는 `${profileId}:${key}` 형식으로 네임스페이스.
- 예: `123e4567:e8b2:preferred_quality`, `123e4567:e8b2:playback_speed`.
- 프로필 전환 시 키 접두사를 바꿔 읽기. 프로필 간 설정 혼재 방지.
- 대안: 프로필별 별도 DataStore 파일. 단 파일 관리 복잡도 증가로 1인스턴스+키 네임스페이스를 권장.

### 2.4 멀티모듈 의존성 방향
```
:feature:*  →  :domain  ←  :data
:domain     →  :core:common
:data       →  :domain, :core:database, :core:network
:app        →  :feature:*, :core:di
```
순환 의존 금지. `:domain`은 순수 Kotlin 모듈이며 데이터·Android 의존성을 갖지 않음. `:feature`는 `:domain`의 유스케이스만 호출.

## 3. Phase 2~8 상세 체크리스트 및 완료 기준

### Phase 2: 동영상 클라이언트 기초(데이터 소스·DB·화면·배포 인프라)
- [ ] GitHub Actions 워크플로우(`.github/workflows/build.yml`) 작성: Debug APK 빌드
- [ ] **Debug APK 빌드 검증 완료**(아티팩트 업로드)
- [ ] Room DB 스키마 및 프로필 격리 DAO 구현
- [ ] DataStore 프로필 격리 설정 저장소 구현
- [ ] Hilt DI 및 모듈 의존성 구성(순환 의존 없음)
- [ ] 기본 Compose 화면(홈, 채널, 재생목록, 설정) 스켈레톤
- 완료 기준: `git status` 깨끗, Debug APK가 GitHub Actions에서 성공, Pi에서 `gradle` 빌드 불필요(CI 전용)

### Phase 3: 동영상 클라이언트(CRUD·프로필 백업/복원·잠금·휴지통)
- [ ] 채널/동영상 CRUD(구독·해제·즐겨찾기·내보내기)
- [ ] 프로필 PIN 잠금 및 잠금 해제
- [ ] 시청 기록 및 휴지통(복원/완전 삭제)
- [ ] 프로필 데이터 백업/복원 기본 구현(SPEC.md 기준)
- 완료 기준: 프로필별 데이터 격리 단위 테스트 통과, 백업/복원 검증, Debug APK CI 통과

### Phase 4: 재생 클라이언트
- [ ] YouTube Data API v3 검색·동영상 정보 조회
- [ ] 임베디드 플레이어 연동(WebView/iframe) 및 기본 재생 제어(재생/일시정지/탐색)
- [ ] 재생 속도, 품질 힌트 적용(프로필 DataStore 연동)
- 완료 기준: 재생 화면 안정적 동작, Debug APK CI 통과

### Phase 5: 동영상 플레이어(YouTube 웹뷰 플레이어 + 로컬 재생 목록)
- [ ] 로컬 재생 목록 연동 재생
- [ ] PIP / 화면 내 미니 플레이어
- [ ] 배경 오디오 미구현(정책 준수) 문서화
- 완료 기준: 재생 목록 순차 재생, PIP 동작, Debug APK CI 통과

### Phase 6: 재생 목록 및 정렬 기능
- [ ] A-B 반복(클라이언트 `seekTo` 래퍼)
- [ ] 재생 속도 클램프(YouTube 허용 속도 매핑)
- [ ] 재생 목록 정렬/반복/혼합 재생
- 완료 기준: A-B 반복 단위 테스트, 재생 속도 매핑 검증, Debug APK CI 통과

### Phase 7: 검증(API 26, 구형 Android, 태블릿, 폴더블, 시청 이력, UI/UX)
- [ ] API 26(Android 8.0) 실기기/로보일렉트릭 테스트
- [ ] 태블릿·폴더블 화면 분기(반응형 레이아웃) 확인
- [ ] 시청 이력, 북마크, UI/UX 완성
- 완료 기준: 다수 폼팩터에서 Debug APK 정상 설치/실행, CI 통과

### Phase 8: 배포(릴리스 빌드, APK, GitHub Releases 배포)
- [ ] 릴리스 빌드(서명) 구성
- [ ] APK를 GitHub Releases에 배포
- [ ] API 키·OAuth 시크릿 미커밋 최종 확인
- 완료 기준: 서명 릴리스 APK 배포, `git status` 깨끗, Phase 1~8 산출물 완료

## 4. 완료 요약(Phase 1 산출물)
- `docs/POLICY_CONSTRAINTS.md`: YouTube 정책 기반 허용/금지 매트릭스 및 대체 방안.
- `docs/PHASE1_PLAN.md`: 기술 스택, Room+DataStore 프로필 격리 설계, Phase 2~8 체크리스트.
