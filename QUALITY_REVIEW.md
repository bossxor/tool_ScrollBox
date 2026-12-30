# ScrollBox: 배포 APK와 소스 프로젝트를 구분한 점검

검토 기준: 현재 `main` + 주간 개선 PR. 배포 APK는 레거시 패치 기반이고 Compose 소스와 버전이 다르다. 아래 소스 관찰을 배포 앱에서 재현된 버그로 단정하지 않는다.

| 항목 | 판정 | 근거 |
|---|---|---|
| APK 파일 무결성(압축 구조) | 통과 | `unzip -t releases/ScrollBox.apk` 오류 없음. 서명·설치·기능을 검증한 결과는 아님 |
| 배포 vs Compose 문서 | 정리됨 | README가 배포 APK(1.0.18)와 Compose 소스(`ScrollBox/`, 1.0.1)를 구분한다 |
| 파일 삭제·붙여넣기(Compose) | 개선됨 | 삭제 확인 대화상자, 성공/실패 개수 Toast, 잘라내기 실패 항목만 클립보드 유지. 단일 삭제 문구도 정리 |
| 이동 결과 판정(Compose) | 개선됨 | `MoveResult`로 이동 완료 / 복사만 됨 / 실패 구분. `FileOpsTest`로 회귀 고정 |
| 폴더·txt 생성(Compose) | 개선됨 | 이미 있는 이름·경로 문자 거절, 실패 시 Toast |
| 즐겨찾기 삭제(Compose) | 개선됨 | `MainScope` 대신 `rememberCoroutineScope` 사용 |

**남은 후보**
1. Compose 뷰어를 배포 APK(EPUB 목차·삽화·내장 글꼴 등) 기능 수준에 맞추기
2. Unix `gradlew` 추가 및 CI에서 `./gradlew test` 실행
3. 대용량 텍스트 스트리밍/부분 로드(현재 전체 `readBytes`)

**미검증:** Android 설치·화면·이어읽기·백업 복원, 배포 APK와 Compose의 동작 일치 여부. 실제 단말과 사용자 파일에는 접근하지 않았다.
