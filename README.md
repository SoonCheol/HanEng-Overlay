# 한영 상태 표시기 (HanEng Overlay)

갤럭시 탭 S11 울트라 + 삼성 정품 포고핀 물리 키보드용 Kotlin 앱. 초기 버전 0.1.0.

## 기능
- 접근성 서비스가 실제 입력 포커스(FOCUS_INPUT)를 확인한다. 활성·편집 가능·화면에 표시되는 입력 노드에 포커스가 있을 때만 배지를 표시한다.
- 우측 상단에 48×36dp, 반투명 어두운 배경, 흰색 굵은 `한` / `EN` 배지를 표시한다. 배지는 키보드 포커스를 가져가지 않는다.
- `KEYCODE_LANGUAGE_SWITCH`(204), `KEYCODE_EISU`(212), `KEYCODE_KANA`(218)의 최초 ACTION_DOWN만 토글한다. 키는 소비하지 않으며 반복 DOWN과 UP은 무시한다.
- 배지를 탭하면 표시만 반전한다. 서비스 시작 시 EN으로 초기화한다. 잠금/화면 꺼짐/서비스 종료 시 배지를 숨긴다.
- 메인 화면에 오버레이와 접근성 설정 버튼 2개만 제공한다. 권한 상태도 버튼에 표시한다.
- 입력 문자열, 비밀번호, 앱 이름, 키 입력 이력을 읽거나 저장하지 않는다. 인터넷 권한 및 외부 전송 없음.

## 빌드
Android Studio 불필요. GitHub Actions `Android APK Build`는 main push 또는 수동 실행 시 JDK 17, SDK 35, Gradle 8.9, AGP 8.7.3, Kotlin 2.1.10을 사용한다. Gradle 배포판은 CI의 setup-gradle에서 설치하므로 래퍼 바이너리는 포함하지 않았다.

`testDebugUnitTest` 및 `assembleDebug` 성공 후 `HanEng-Overlay-debug-<run_number>` Artifacts에 APK를 올린다. Actions 실행 결과 화면에서 ZIP을 내려받아 `app-debug.apk`를 추출해 설치한다. 디버그 서명은 빌드 환경마다 바뀔 수 있으므로 다음 APK로 업데이트하려면 기존 앱 삭제 후 설치가 필요할 수 있다. 정식 업데이트용 서명은 별도 설정이 필요하다.

## 설치 및 실기 확인
1. APK 설치 후 앱 실행. 다른 앱 위에 표시 권한 허용, 접근성 서비스 활성화. 출처 제한으로 접근성 설정이 막히면 Android에서 제한된 설정 허용 여부를 확인한다.
2. 삼성 노트, Chrome 주소창 등에서 실제 텍스트 입력창에 포커스한다. 우측 상단에 배지가 나타나는지 확인한다.
3. 현재 실제 입력 언어와 배지가 다르면 배지를 한 번 탭한다.
4. 포고핀 키보드의 한영 키를 3회 눌러 실제 입력 언어와 배지가 매번 일치하는지 확인한다. 길게 눌러도 최초 DOWN에서만 바뀌는지 확인한다.
5. 배지를 탭하여 실제 입력 언어가 변하지 않고 표시만 바뀌는지 확인한다.
6. 입력 포커스가 해제된 화면, 홈, 다른 비입력 앱, 잠금 화면에서 배지가 숨겨지는지 확인한다. 빈 영역을 탭해도 앱이 편집 포커스를 유지하는 경우 배지가 남을 수 있다.
7. 세로/가로 전환과 일반 키 입력, 서비스 비활성화 및 오버레이 권한 해제도 확인한다.

## 알려진 제약 / 미검증
- 배지는 삼성 IME의 내부 상태를 조회하지 않는 추정값이다. 전용 키가 OS나 IME에 의해 선처리되거나 다른 코드로 전달되는 경우 토글되지 않을 수 있다. 소프트 키보드, 자동 언어 전환, 복수 입력 언어, 다른 단축키는 동기화되지 않을 수 있다. 실기 키코드는 아직 확인하지 못했다.
- 접근성 노드를 올바르게 노출하지 않는 일부 웹/커스텀 편집기, 보안 화면, DeX/외부 디스플레이, 오버레이를 금지하는 앱에서 표시되지 않을 수 있다. 위치는 우측 상단 고정이며 위치 설정은 초기판에 없다.
- 접근성 서비스가 비활성화되거나 다른 서비스가 키 필터를 선점할 경우 키 이벤트 감지가 제한될 수 있다.
- 이 소스의 JVM 상태 머신은 별도 스모크 테스트 대상이다. Android 빌드와 실제 기기 동작은 CI 및 실기 검증 전까지 완료로 간주하지 않는다.

## 변경 기록
- 0.1.0: Kotlin 프로젝트 초기 구현, 권한 화면, 접근성 포커스 추적, 언어 키 토글, 수동 보정, JUnit 테스트 및 APK CI 추가.

## 기술 참고
- https://developer.android.com/reference/android/accessibilityservice/AccessibilityService
- https://developer.android.com/reference/android/accessibilityservice/AccessibilityServiceInfo
- https://developer.android.com/reference/android/view/KeyEvent
- https://developer.android.com/build/releases/agp-8-7-0-release-notes
