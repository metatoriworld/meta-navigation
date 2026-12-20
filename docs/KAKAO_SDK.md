# 카카오 길찾기 SDK 연동 준비

v0.2에는 카카오 SDK 인증, 지도, 경로 탐색 테스트 화면이 추가되었습니다. APK의 카카오 실제 지도 연결 버튼에서 네이티브 앱 키를 직접 입력하고 표시된 키 해시를 등록하세요. 실제 주행 안내는 테스트 전 단계입니다.

## 등록
1. [카카오 개발자센터](https://developers.kakao.com/)에서 앱 생성.
2. 네이티브 앱 키의 Android 플랫폼 패키지명에 `com.metatoriworld.metanavigation` 등록.
3. 테스트할 APK의 서명 인증서 SHA-1 Base64 키 해시 등록.
   Android Studio의 디버그 키 기준:
   ```sh
   keytool -exportcert -alias androiddebugkey -keystore ~/.android/debug.keystore -storepass android | openssl sha1 -binary | openssl base64
   ```
   GitHub Actions의 임시 디버그 키는 매번 달라질 수 있으므로 실제 연동 테스트에는 고정된 개인 테스트 서명 키를 안전하게 관리해야 합니다. 인증서 해시 자체는 비밀키가 아닙니다.
4. 네이티브 앱 키는 로컬 설정으로 관리하며 공개 저장소에는 넣지 않습니다.

## SDK 의존성
공식 개발 문서의 Maven 주소는 settings.gradle에 등록되어 있습니다. v0.1에서 선택적인 SDK 의존성 확인만 할 수 있습니다:
```sh
gradle :app:verifyKakaoSdk
```
실제 구현은 기본 UI에 종속되지 않도록 KNSDK + KNMapView를 사용합니다. 현재 준비된 버전은 공식 공지의 1.12.8-hotfix06이며, SDK 초기화 및 API 시그니처는 실제 AAR과 공식 문서로 확인한 뒤 적용해야 합니다.
- [길찾기 SDK 시작하기](https://developers.kakaomobility.com/guide/android/start.html)
- [SDK API 레퍼런스](https://developers.kakaomobility.com/reference/android-ref-kotlin/)
- [SDK with UI 예제](https://developers.kakaomobility.com/tutorials/and_01.html)
- [무료 쿼터와 제휴](https://developers.kakaomobility.com/price/)

## 연동 설계
NavigationEngine 인터페이스에 실제 SDK 어댑터 추가:
- 초기화 (KNSDK.install 및 네이티브 앱 키 인증, 오류 처리)
- 데이터 사용 안내 및 GPS 권한 요청
- KNMapView 초기화/바인딩 → 위치/지도 표시 및 카메라 추종
- 목적지 검색 결과의 올바른 좌표 변환 및 KNPOI 생성
- KNTrip 생성 및 경로 탐색 → KNGuidance 시작
- 위치/경로/안전/음성/상태 콜백 → 자체 카드 UI
- 종료, 경로 이탈 재탐색, 생명주기 및 음성 안내 관리

실제 길 안내, 목적지 검색, 제한속도, 단속 정보, 교통정보는 위 단계와 실기기 검증 이후만 활성화합니다. Android Auto는 이번 범위에 포함되지 않습니다.
