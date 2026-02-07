# SEDS (Social Engineering Decision Shield)
## 보이스피싱 의사결정 인터락 플랫폼

> **특허 출원**: 의사결정 인터락 (Decision Interlock)  
> **버전**: v1.0 (MVP)  
> **개발 상태**: ✅ 핵심 엔진 구현 완료

---

## 📖 문서 구조

이 프로젝트의 모든 설계 및 구현 문서는 `docs/` 폴더에 있습니다:

```
SEDS/
├── README.md                              ← 이 파일 (프로젝트 개요)
├── docs/
│   ├── 00_Quick_Start.md                  ← 🚀 여기서 시작!
│   ├── 01_Complete_Implementation.md      ← 📝 실제 코드 전체 (메인 참고서)
│   ├── 02_Architecture_Patent.md          ← 🏗️ 특허 기반 아키텍처
│   ├── 03_Development_Roadmap.md          ← 🗓️ 개발 로드맵
│   └── 04_Architecture_Diagrams.md        ← 📊 시각적 다이어그램
└── app/
    └── src/
        └── main/
            └── java/com/seds/app/
                ├── MainActivity.kt
                ├── InterlockActivity.kt
                ├── service/
                │   └── SedsAccessibilityService.kt
                └── core/
                    ├── RiskScoreEngine.kt
                    ├── RiskLevel.kt
                    └── PhoneStateReceiver.kt
```

---

## 🚀 빠른 시작

### 1. 문서 읽기 순서

처음 시작하시는 분:
1. **`docs/00_Quick_Start.md`** - 5분 안에 전체 이해
2. **`docs/01_Complete_Implementation.md`** - 실제 코드 참고하면서 개발
3. **`docs/02_Architecture_Patent.md`** - 깊이 있는 아키텍처 이해 (필요시)

### 2. 안드로이드 스튜디오에서 문서 보기

**방법 1**: 프로젝트 뷰에서 직접 열기
```
1. 왼쪽 Project 탭에서 docs/ 폴더 찾기
2. 문서 더블클릭
3. Markdown Preview 버튼 클릭 (오른쪽 상단)
```

**방법 2**: Markdown Preview 사이드바
```
1. View → Tool Windows → Markdown Preview
2. docs/ 폴더의 .md 파일 클릭
3. 오른쪽에 렌더링된 문서 표시
```

**방법 3**: 에디터에서 분할 보기
```
1. 문서 열기
2. Ctrl+Shift+O (Mac: Cmd+Shift+O)
3. 왼쪽: 코드, 오른쪽: 문서
```

### 3. 개발 환경 설정

```bash
# 최소 요구사항
- Android Studio Hedgehog | 2023.1.1 이상
- Android SDK 26 이상
- Kotlin 1.9 이상
- 실제 기기 (통화 테스트용)

# 빌드
./gradlew assembleDebug

# 실행
./gradlew installDebug

# 로그 확인
adb logcat -s SEDS SEDS_Risk SEDS_Phone
```

---

## 📋 현재 구현 상태

### ✅ 완료된 기능 (v1.0)

| 컴포넌트 | 상태 | 파일 |
|---------|------|------|
| **접근성 서비스** | ✅ | `SedsAccessibilityService.kt` |
| **위험도 엔진** | ✅ | `RiskScoreEngine.kt` |
| **통화 감지** | ✅ | `PhoneStateReceiver.kt` |
| **인터락 화면** | ✅ | `InterlockActivity.kt` |
| **메인 화면** | ✅ | `MainActivity.kt` |
| **4단계 상태 머신** | ✅ | `RiskScoreEngine.kt` |

### 🔜 다음 단계 (v1.1 - Phase 2)

- [ ] Cross-Session Lock (재부팅 후에도 인터락 유지)
- [ ] 온디바이스 AI (TensorFlow Lite)
- [ ] 증거 보관함 (Decision Blackbox)
- [ ] 이중 잠금 플랫폼 (서버 연동)

---

## 🎯 핵심 기능

### 의사결정 인터락 메커니즘

```
통화 중 + 은행 앱 + 이체 화면
        ↓
위험도 산출 (0-100점)
        ↓
80점 이상 → 🔴 인터락 발동
        ↓
전체 화면 경고 + 10초 쿨다운
        ↓
사용자가 다시 판단할 시간 확보
```

### 특허 기술 적용

이 프로젝트는 **의사결정 인터락** 특허 기술을 구현합니다:
- **110: 감지부** - 통화/앱 상태 감지
- **120: 위험도 산출부** - 실시간 점수 계산
- **130: 인터락 제어부** - UI 차단 및 경고
- **140: 권한 복구부** - 시간/재인증 기반 해제

---

## 🛠️ 주요 명령어

### 개발
```bash
# 빌드
./gradlew build

# 디버그 설치
./gradlew installDebug

# 로그 (실시간)
adb logcat -s SEDS SEDS_Risk SEDS_Phone

# 위험도만 보기
adb logcat | grep "위험도:"

# 인터락 발동만 보기
adb logcat | grep "인터락 발동"
```

### 디버깅
```bash
# 현재 포그라운드 앱 확인
adb shell dumpsys window | grep mCurrentFocus

# 접근성 서비스 상태 확인
adb shell settings get secure enabled_accessibility_services

# 앱 강제 종료
adb shell am force-stop com.seds.app
```

---

## 📞 통화 테스트 시나리오

### 시나리오 1: 보이스피싱 차단 (성공 케이스)

```
1. 전화 받기 (누구든)
   → 로그: "📞 통화 시작!"
   → 점수: 30점

2. 통화 중 은행 앱 실행 (예: KB국민은행)
   → 로그: "🏦 은행앱: true"
   → 점수: 80점 (30+30+20)
   → 토스트: "🚨 위험! 이체 진행 중"

3. 이체 화면 진입
   → 로그: "💰 이체화면: true"
   → 점수: 130점 → 100점 (상한)

4. "확인" 버튼 클릭
   → 로그: "🔴🔴🔴 인터락 발동! 이유: 이체 확인"
   → 전체 화면 빨간 경고
   → 10초 쿨다운
   → 뒤로가기 (송금 취소)
```

### 시나리오 2: 일반 이체 (주의 케이스)

```
1. 은행 앱 실행 (통화 없음)
   → 점수: 30점

2. 이체 화면 진입
   → 점수: 80점
   → 토스트: "🚨 위험! 이체 진행 중"

3. 확인 버튼 클릭
   → 인터락 발동 (10초 쿨다운)
   → 사용자가 본인 의사로 진행 가능
```

---

## 📚 자주 묻는 질문 (FAQ)

### Q1: 문서가 안 보여요
**A**: 안드로이드 스튜디오에서 Markdown 플러그인 활성화
```
Settings → Plugins → Markdown 검색 → 설치
```

### Q2: 접근성 서비스가 작동 안 해요
**A**: 설정 → 접근성 → SEDS 켜기
```
adb shell settings put secure enabled_accessibility_services com.seds.app/.service.SedsAccessibilityService
```

### Q3: 로그가 안 나와요
**A**: 로그캣 필터 확인
```
adb logcat -c  # 기존 로그 지우기
adb logcat -s SEDS SEDS_Risk SEDS_Phone
```

### Q4: 은행 앱이 감지 안 돼요
**A**: `BANK_PACKAGES`에 패키지명 추가
```kotlin
// SedsAccessibilityService.kt
private val BANK_PACKAGES = setOf(
    "com.wooribank.smart",
    "com.your.bank.package",  // 여기에 추가
)
```

패키지명 확인:
```bash
adb shell dumpsys window | grep mCurrentFocus
```

---

## 🔗 관련 링크

- **특허 명세서**: `특허출원_의사결정_인터락.pdf`
- **사업계획서**: `SEDS_사업계획서.pdf`
- **아키텍처 설계**: `docs/02_Architecture_Patent.md`
- **개발 로드맵**: `docs/03_Development_Roadmap.md`

---

## 👥 팀

- **개발**: 형님 (Lingora)
- **아키텍처 설계**: Claude (Anthropic)
- **특허 출원**: 의사결정 인터락

---

## 📄 라이센스

Copyright © 2026 Lingora. All rights reserved.

---

## 🚨 중요 공지

### 개발 시 주의사항

1. **개인정보 보호**: 실제 통화 녹음 기능 개발 시 사용자 동의 필수
2. **배터리 최적화**: Selective Trigger 사용하여 AI 활성화 최소화
3. **오탐 최소화**: 임계값 조정하여 일반 이체 방해 최소화
4. **Cross-Session Lock**: Phase 2에서 재부팅 후에도 인터락 유지

### 다음 스프린트 체크리스트

- [ ] `docs/01_Complete_Implementation.md` 정독
- [ ] 실제 기기에서 통화 테스트
- [ ] 주요 은행 앱 3개 이상 테스트
- [ ] 로그 분석하여 오탐/미탐 확인
- [ ] Cross-Session Lock 구현 시작

---

**마지막 업데이트**: 2026-02-07  
**버전**: 1.0.0  
**문서 작성**: Claude (Anthropic)
