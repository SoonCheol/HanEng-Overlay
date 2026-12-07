# 한영 상태 표시기 (HanEng Overlay)

갤럭시 탭 S11 울트라 + 삼성 정품 포고핀 물리 키보드용 Kotlin 앱. 버전 0.1.5 (진단용).

## 기능
- 접근성 서비스가 실제 입력 포커스(FOCUS_INPUT)를 확인한다. 활성·편집 가능·화면에 표시되는 입력 노드에 포커스가 있을 때만 배지를 표시한다.
- 60dp 원형 배지, 검정 외곽 3dp·흰색 내부 3dp 이중 테두리. 문자 없음. 한국어는 제공받은 원본 이미지의 태극 영역을 빌드 전에 149×149 PNG로 정확히 잘라 사용하며, 영어는 별 50개·줄 13개를 유지한 미국 국기 전체를 비율대로 원 안에 표시한다. 배지는 키보드 포커스를 가져가지 않는다. 드래그 위치를 저장하고 회전 시 화면 안에 맞춘다.
- `KEYCODE_LANGUAGE_SWITCH`(204), `KEYCODE_EISU`(212), `KEYCODE_KANA`(218)의 최초 ACTION_DOWN만 토글한다. 키는 소비하지 않으며 전용 키의 반복 DOWN과 UP은 무시한다. 삼성 포고핀 한영 키가 웹에서 오른쪽 Alt로 표시된 사용자 보고에 따라 `KEYCODE_ALT_RIGHT`(58) 단독 누름은 일치하는 UP에서 한 번 토글한다. 다른 키/수정키 조합, 취소, 짝 없는 UP은 무시한다. Shift+Space 및 Ctrl+Space는 정확한 수정키 조합의 최초 DOWN만 처리한다. 세 방식은 설정에서 개별 활성화 가능하며 기본값은 켜짐. 왼쪽 Alt+Shift는 제외한다.
- 배지를 탭하면 표시만 반전하며 드래그는 위치만 변경한다. 서비스 시작 시 EN으로 초기화한다. 잠금/화면 꺼짐/서비스 종료 시 배지를 숨긴다.
- 메인 화면에 오버레이·접근성 설정 및 버전/업데이트 확인 버튼을 제공한다. 권한 상태도 버튼에 표시한다.
- 입력 문자열, 비밀번호, 앱 이름, 키 입력 이력을 읽거나 저장하지 않는다. 인터넷 권한은 GitHub Releases 업데이트 조회/다운로드에만 사용한다. 입력 내용 외부 전송 없음.

## 한영 상태 진단 (0.1.5)
- 메인 화면의 '한영 상태 진단'에서 현재 subtype languageTag/locale/hash/mode/extraValue, 물리 키보드 힌트, 이전 subtype 및 명시적으로 허용한 Secure IME 설정 3개를 조회한다. 화면 활성 중에만 0.5초 간격으로 표시한다.
- 테스트 입력칸에 임의의 글자를 직접 입력하여 언어를 확인하고, 실제 한글/영어 기록 버튼으로 각각 2회 이상 번갈아 기록한다. 입력칸의 텍스트는 진단 코드가 읽거나 기록하지 않는다. 기록은 메모리에만 유지하며 최대 12개, 복사 버튼으로 IME 메타데이터와 수동 언어 라벨만 클립보드에 제공한다. 네트워크 전송 없음.
- 비교 결과는 감지 후보일 뿐이다. 삼성 키보드 내부 상태 조회 성공을 보장하지 않는다. 기존 추정 배지, 디자인, 이동과 업데이트 동작은 이번 진단 단계에서 변경하지 않는다.
- API 참고: https://developer.android.com/reference/android/view/inputmethod/InputMethodManager / https://developer.android.com/reference/android/view/inputmethod/InputMethodSubtype / https://developer.android.com/reference/android/provider/Settings.Secure

## 빌드
- 원본 WebP는 `artwork/taegeuk_reference.webp`에 바이트 단위로 보존한다. `tools/prepare_taegeuk.py`가 SHA-256과 디코딩, 크기, PNG 픽셀 일치를 검사한 뒤 앱 리소스를 생성한다. CI에서 자동 실행되며 로컬 Gradle 빌드 전에는 `python -m pip install Pillow==11.3.0` 및 `python tools/prepare_taegeuk.py`를 실행한다. 앱 실행 중 이미지 크롭은 하지 않는다.
Android Studio 불필요. GitHub Actions `Android APK Build`는 main push 또는 수동 실행 시 JDK 17, SDK 35, Gradle 8.9, AGP 8.7.3, Kotlin 2.1.10을 사용한다. Gradle 배포판은 CI의 setup-gradle에서 설치하므로 래퍼 바이너리는 포함하지 않았다.

### 자동 업데이트 및 배포 서명
- main 빌드 성공 시 두 서명 Secrets가 있으면 동일한 PKCS12 개인 키로 release APK를 서명하고, Artifacts 및 GitHub Releases에 APK와 update.json을 올린다. 버전 코드는 Actions 실행 번호 + 1이며, 동일 태그는 덮어쓰지 않는다.
- 앱을 열 때 자동 확인, 업데이트 버튼으로 수동 확인. 새 버전은 사용자 동의 후 앱에서 다운로드한다. SHA-256, 패키지명, 버전 코드, 설치된 앱과 서명 일치 여부를 확인하고 Android 설치 화면을 띄운다. 최종 설치 확인 및 최초 출처 허용은 사용자가 한다. 서비스가 실행 중이어도 메인 화면을 열지 않으면 백그라운드 확인하지 않는다.
- 키와 암호는 저장소/채팅/로그에 공개하지 말 것. PC에서 키를 생성해 안전하게 백업한 뒤 GitHub Settings → Secrets and variables → Actions에 `HANENG_KEYSTORE_B64` (PKCS12 전체 파일 Base64), `HANENG_KEY_PASSWORD` (암호)를 등록한다. 키 별칭은 `haneng`, 키/저장소 암호는 동일하다.
- 키 생성 예시 (JDK keytool, Android Studio 불필요): `keytool -genkeypair -storetype PKCS12 -keystore HanEng-Overlay.p12 -alias haneng -keyalg RSA -keysize 3072 -validity 10000`. 기존 키를 재생성하지 말 것. 이후 PowerShell에서 `[Convert]::ToBase64String([IO.File]::ReadAllBytes((Resolve-Path 'HanEng-Overlay.p12').Path)) | Set-Clipboard`로 첫 Secret 값 복사 가능. 등록 후 클립보드 지우기.
- Secrets가 둘 다 없으면 테스트 및 디버그 APK만 생성하고 Releases 배포는 하지 않는다. 디버그 앱을 배포 서명 앱으로 덮어쓸 수 없으므로 최초 실사용 설치는 signed release 권장. 두 Secrets 중 하나만 있거나 서명이 실패하면 빌드는 실패한다. 최초 등록 후 Actions에서 Run workflow 실행.

## 설치 및 실기 확인
1. APK 설치 후 앱 실행. 다른 앱 위에 표시 권한 허용, 접근성 서비스 활성화. 출처 제한으로 접근성 설정이 막히면 Android에서 제한된 설정 허용 여부를 확인한다.
2. 삼성 노트, Chrome 주소창 등에서 실제 텍스트 입력창에 포커스한다. 우측 상단에 배지가 나타나는지 확인한다.
3. 현재 실제 입력 언어와 배지가 다르면 배지를 한 번 탭한다.
4. 포고핀 키보드의 한영 키를 3회 눌러 실제 입력 언어와 배지가 매번 일치하는지 확인한다. 길게 눌러도 한 번만 바뀌는지, 오른쪽 Alt 조합은 표시를 바꾸지 않는지 확인한다.
5. 배지를 탭하여 실제 입력 언어가 변하지 않고 표시만 바뀌는지 확인한다.
6. 입력 포커스가 해제된 화면, 홈, 다른 비입력 앱, 잠금 화면에서 배지가 숨겨지는지 확인한다. 빈 영역을 탭해도 앱이 편집 포커스를 유지하는 경우 배지가 남을 수 있다.
7. 세로/가로 전환과 일반 키 입력, 서비스 비활성화 및 오버레이 권한 해제도 확인한다.

## 알려진 제약 / 미검증
- 배지는 삼성 IME의 내부 상태를 조회하지 않는 추정값이다. 전용 키가 OS나 IME에 의해 선처리되거나 다른 코드로 전달되는 경우 토글되지 않을 수 있다. 소프트 키보드, 자동 언어 전환, 복수 입력 언어, 다른 단축키는 동기화되지 않을 수 있다. 웹 키 테스트에서 오른쪽 Alt로 표시됨을 사용자가 확인했다. 실제 접근성 KeyEvent 전달과 삼성 IME 상태 일치 여부는 아직 미검증이다.
- 접근성 노드를 올바르게 노출하지 않는 일부 웹/커스텀 편집기, 보안 화면, DeX/외부 디스플레이, 오버레이를 금지하는 앱에서 표시되지 않을 수 있다. 드래그 위치 및 회전 보정은 실기 검증이 필요하다.
- 접근성 서비스가 비활성화되거나 다른 서비스가 키 필터를 선점할 경우 키 이벤트 감지가 제한될 수 있다.
- 이 소스의 JVM 상태 머신은 별도 스모크 테스트 대상이다. Android 빌드와 실제 기기 동작은 CI 및 실기 검증 전까지 완료로 간주하지 않는다.

## 변경 기록
- 0.1.5: 실제 한영 상태 조회 후보를 비교하는 별도 진단 화면 추가. 기존 오버레이 동작 유지, 입력 문자 수집 없음. 실기에서 후보 검증 후 정식 감지 방식 결정.
- 0.1.4: 0.1.3의 손상 WebP를 사용자 원본과 동일한 데이터로 복원, 빌드 단계 무결성 확인 및 PNG 생성, nullable 디코딩/배지 생성·윈도우 이동·제거 예외 방어, Android 11+ WindowContext 사용. 태극 원본 변경 또는 대체 문양 없음(예외 시 흰 중심만 표시). 기존 단축키·드래그·서명 및 업데이트 유지. 실기 크래시 로그 및 정상 동작 확인 필요.
- 0.1.3: 원형 이중 테두리 국기 배지(문자 없음), 드래그 및 위치 저장, Shift+Space/Ctrl+Space 감지, 전환 방식 개별 설정. 사용자 제공 태극 원본 이미지 사용. 실기 검증 대기.
- 0.1.2: 오른쪽 Alt 단독 키 누름 감지, 조합/반복/취소 방지, 상태 머신 단위 테스트 추가. 기존 기능 유지. 접근성 실제 키 이벤트 및 입력 언어 동기화 실기 검증 대기.
- 0.1.1: GitHub Releases 자동 확인/다운로드, SHA-256 및 동일 서명 검증, 설치 화면, 서명된 APK 배포 CI. 기존 SDK 설치 실패 원인인 setup-android 단계 제거. 실제 빌드/업데이트 검증 대기.
- 0.1.0: Kotlin 프로젝트 초기 구현, 권한 화면, 접근성 포커스 추적, 언어 키 토글, 수동 보정, JUnit 테스트 및 APK CI 추가.

## 기술 참고
- https://developer.android.com/reference/android/accessibilityservice/AccessibilityService
- https://developer.android.com/reference/android/accessibilityservice/AccessibilityServiceInfo
- https://developer.android.com/reference/android/view/KeyEvent
- https://developer.android.com/build/releases/agp-8-7-0-release-notes
