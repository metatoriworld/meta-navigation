# META NAVIGATION

메타토리의 개인용 자동차 내비게이션 Android 앱.

## v0.1 — 주행 화면 프로토타입
- 차량 중심의 커스텀 내비게이션 화면 (세로 / 가로 및 넓은 화면)
- 명확히 표시되는 모의 주행: 다음 회전, 남은 거리, ETA, 속도, 종료
- 실제 GPS 계기판: 위치 권한, 속도, 좌표, 방위, 정확도, 위치 신호 상태
- 주간/야간 테마, 차량 아이콘 변경, 목적지 이름 입력
- 주행 중 화면 유지, 화면 종료 시 GPS/시뮬레이션 정리
- GitHub Actions 디버그 APK 빌드

**중요:** v0.1의 지도는 미리보기용 가상 도로이며 실제 경로가 아닙니다. GPS 계기판은 실시간 위치만 표시합니다. 도로 제한속도, 단속 정보, 실제 길 안내, 교통정보, 재탐색은 아직 구현되지 않았습니다. 실제 주행 안내용으로 사용하지 마세요.

## APK 받기
1. GitHub 저장소의 **Actions** → **Build Android APK**
2. 성공한 실행을 선택
3. **Artifacts**의 `meta-navigation-debug` 다운로드
4. ZIP 압축을 풀고 APK를 안드로이드에 설치합니다. 테스트용 디버그 APK입니다.

## 개발
- Android 8.0 이상, Java 17, Gradle 8.9, Android SDK 35
- Android Studio로 프로젝트 열기 또는 `gradle :app:assembleDebug`
- 앱 패키지: `com.metatoriworld.metanavigation`

## 카카오 실시간 내비게이션 연동
현재는 SDK 연결 전의 단계입니다. 실제 모듈/키 등록과 실기기 검증은 [카카오 SDK 연동 계획](docs/KAKAO_SDK.md)을 참고하세요.

개발자 앱 키나 서명 키를 공개 GitHub에 절대 커밋하지 마세요. 주행 화면을 조작할 때는 반드시 정차한 상태에서 사용하세요.
