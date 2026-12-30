# ScrollBox

로컬 파일 탐색 + 텍스트/이미지 뷰어 Android 앱.

패키지: `com.bossxor.scrollbox`

| | |
|---|---|
| 패키지 | `com.bossxor.scrollbox` |
| 배포 APK | **1.0.18** (versionCode **118**) — `releases/ScrollBox.apk` |
| Compose 소스 | `ScrollBox/` — versionName **1.0.1** (versionCode **2**), minSdk 26 / targetSdk 34 |
| 배포 APK 기반 | legacy viewer patch (패키지·브랜딩 교체), minSdk 9 / targetSdk 28 |
| 저장소 | https://github.com/bossxor/tool_ScrollBox |
| 작업 로그 | https://bossxor.netlify.app/ |

> **두 갈래:** 지금 설치해 쓰는 앱은 `releases/ScrollBox.apk`(패치 빌드)다. `ScrollBox/`는 같은 패키지명의 Compose 재작성 소스이며, 기능·버전이 배포 APK와 아직 같지 않다.

## 다운로드

- 작업 로그: [bossxor.netlify.app](https://bossxor.netlify.app/)
- APK: [`ScrollBox.apk`](https://github.com/bossxor/tool_ScrollBox/raw/main/releases/ScrollBox.apk) (v1.0.18)

> **1.0.14에서 올리는 경우:** 1.0.15 이후 버전은 서명 키가 달라 덮어쓰기 설치가 안 됩니다. 앱에서 `Backup & Restore & Init` → 백업 후 삭제·설치하고 복원하세요. 즐겨찾기·글꼴·잠금·정렬 설정은 백업에 없습니다.

```bash
adb install -r releases/ScrollBox.apk
# 서명 충돌 시
adb uninstall com.bossxor.scrollbox
adb install releases/ScrollBox.apk
```

## 주요 기능

기존 뷰어 기능을 유지하고, 아래를 정리·추가했다. (배포 APK 기준)

### 유지 (핵심)
- 파일 탐색: 정렬·필터·복사/이동/삭제/이름변경·폴더·txt 생성·검색·홈 경로 등
- 텍스트 뷰어: 한글 인코딩·이어읽기·검색·책갈피·테마·밝기·볼륨키·전체화면(내비 숨김) 등
- 이미지/만화(zip·cbz 등), 최근 목록, 설정

### EPUB
- 본문 텍스트 읽기·이어읽기·파일 검색. 서식은 표시하지 않고(책의 CSS가 본문에 지정한 내장 글꼴은 적용), DRM 파일은 열 수 없음
- **목차**: 화면 아래 버튼 → 항목이 있는 쪽으로 이동
- **삽화**: 본문에 `[삽화 N]` 표시, 화면 아래 버튼으로 전체 화면 보기(좌우 터치로 넘김)

### 추가
- 앱 잠금: **PIN 또는 패턴 중 택1**(+ 선택적 **생체**: 지문 성공 시 바로 입장, 실패 시 PIN/패턴) + **재잠금 타임아웃**(즉시/1/5/15분)
- 사이드바 하단 버전 표시 (`ScrollBox 1.0.18`)
- 뷰어: 하단 내비만 숨기고, **상태바 표시함** 설정 존중
- **페이지 넘김**: 상하 터치 시 1줄 겹침 — 스크롤 후 넘김에서 한 줄 건너뜀 완화
- **백업/복원**: 설정·최근목록·책갈피(이어읽기 위치)·테마 설정값(배경 이미지 제외)·파일별 인코딩 — 생성 직후 공유 시트
- Android 11+: **모든 파일 접근** 안내 (파일 목록 진입 시)
- 텍스트: 경로별 인코딩 자동 고정(감지 결과 저장·재오픈 시 복원)

- **1.0.18**: EPUB 내장 본문 글꼴 적용(전용 글꼴이 있어야 읽히는 책이 깨지던 문제), 이모지 등 2바이트 문자가 줄바꿈에서 깨지던 문제 수정
- **1.0.17**: EPUB 목차·삽화, 옛 광고 서버 접속 제거, 상태바에 첫 두 줄이 가려지던 문제 수정(두 줄짜리 파일이 빈 화면이던 원인)
- **1.0.16**: EPUB 지원, 파일 목록 두 줄 표시(제목이 좁아지지 않음), 목록 상단 검색 버튼
- **1.0.15**: 파일 정렬 기준(이름순 / 최근 읽은 순)
- **1.0.14**: 파일 목록 날짜를 마지막으로 읽은 날짜+시간으로 표시, 읽고 돌아오면 목록 즉시 갱신
- **1.0.13**: 시작 시 파일 목록이 ~30초 늦게 뜨던 문제 수정(옛 GCM 푸시 등록이 AsyncTask 큐를 막던 것 제거)
- **1.0.12**: 파일 목록 첫 로딩 지연 수정(읽음 진행률 조회 O(n²) → 캐시 맵)
- **1.0.11**: 시작 시 지문 후 PIN/패턴 재입력되던 이중 잠금 화면 수정, 잠금 방식 택1 UI, 사이드바 확대·개선
- **사이드바**: 폴더 즐겨찾기 바로가기(길게 눌러 해제), 뷰어 글꼴 선택(고딕/명조/필기체 등)
- **파일 목록**: 파일별 읽음 진행률(%) 표시

### 숨김·제거
- 광고 / 인앱결제 / 푸시
- 웹 커뮤니티 탭
- 사이드바: 로그인, 공지, FAQ, 버전정보 화면
- 웹소설 설정

## Compose 소스 (`ScrollBox/`)

재작성 중인 Jetpack Compose 프로젝트. 배포 APK의 패치 Java와 코드 경로가 다르다.

```bash
cd ScrollBox
# Windows: gradlew.bat  /  Linux·macOS: ./gradlew
./gradlew :app:test
```

단위 테스트(JVM): 백업 JSON, 안전 이름변경, 파일 이동/생성, 텍스트·EPUB 열기, 읽기 위치 저장.

## 빌드 (패치 APK)

1.0.14 APK를 기준으로 두 단계를 거칩니다. JDK 17, Android SDK(build-tools 35.0.0, android-35), apktool 2.11.1이 필요하고 1단계는 `apktool` 명령이 PATH에 있어야 합니다.

```powershell
git archive -o base.zip 4730267 releases/ScrollBox.apk; Expand-Archive base.zip base
patch/build-file-order.ps1 -WorkDirectory build15 -SourceApk base/releases/ScrollBox.apk
patch/build-epub.ps1 -WorkDirectory build18 -ApktoolJar apktool.jar -SourceApk build15/ScrollBox-1.0.15-unsigned.apk
apksigner sign --ks <keystore> --out ScrollBox.apk build18/ScrollBox-1.0.18-aligned.apk
```

EPUB 변환 자체 점검: `patch/test/EpubCheck.java`.

## 디렉터리

```
releases/ScrollBox.apk   # 배포용 서명 APK
patch/                   # 패치 빌드 스크립트, Java 헬퍼, 레이아웃
ScrollBox/               # Compose 재작성 소스 + 단위 테스트
QUALITY_REVIEW.md        # 배포 APK / Compose 구분 점검 메모
```
