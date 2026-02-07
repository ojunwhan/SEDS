# 🚀 SEDS 빠른 시작 가이드

> **5분 안에 전체 프로젝트 이해하기**

---

## 📖 이 문서는?

SEDS 프로젝트를 **처음 접하는 개발자**를 위한 초고속 가이드입니다.  
자세한 내용은 `01_Complete_Implementation.md`를 참고하세요.

---

## 🎯 SEDS가 뭔가요?

**보이스피싱 의사결정 인터락 플랫폼**

```
사기꾼이 전화로 송금을 유도
        ↓
사용자가 통화 중 은행 앱 실행
        ↓
이체 버튼 누르려는 순간
        ↓
🔴 SEDS가 개입하여 화면 차단!
        ↓
10초 쿨다운 → 사용자가 다시 생각할 시간
```

---

## 🏗️ 프로젝트 구조 (핵심만)

```
app/src/main/java/com/seds/app/
├── MainActivity.kt                    ← 메인 화면
├── InterlockActivity.kt               ← 🔴 전체 화면 경고
├── service/
│   └── SedsAccessibilityService.kt   ← ⭐ 핵심 엔진
└── core/
    ├── RiskScoreEngine.kt             ← 위험도 계산
    ├── RiskLevel.kt                   ← enum
    └── PhoneStateReceiver.kt          ← 통화 감지
```

---

## ⚙️ 핵심 동작 원리

### 1️⃣ 감지 (SedsAccessibilityService)

```kotlin
// 통화 감지
PhoneStateReceiver → RiskScoreEngine.setCallState(true)

// 은행 앱 감지
onAccessibilityEvent() → BANK_PACKAGES 체크 → setBankAppState(true)

// 이체 화면 감지
scanForRisk() → "이체" 키워드 발견 → setTransferScreenState(true)
```

### 2️⃣ 위험도 계산 (RiskScoreEngine)

```
통화 중:          +30점
은행 앱:          +30점
통화 + 은행:      +20점 (보너스)
이체 화면:        +50점
─────────────────────────
합계:            130점 → 100점 (상한)
```

### 3️⃣ 상태 전이

```
[S0] 0-40점   → 정상
[S1] 41-60점  → 감시 (토스트 경고)
[S2] 61-80점  → 의심 (확인 버튼 시 차단)
[S3] 81-100점 → 위험 (즉시 차단)
```

### 4️⃣ 인터락 발동 (InterlockActivity)

```kotlin
점수 80점 이상 + 확인 버튼 감지
        ↓
blockNow("이체 확인")
        ↓
1. 전체 화면 빨간 경고
2. 10초 카운트다운
3. 버튼 비활성화
4. 뒤로가기 (은행 앱에서 나감)
```

---

## 🔧 개발 환경 설정 (30초)

```bash
# 1. 프로젝트 열기
Android Studio → Open → SEDS 폴더

# 2. 빌드
./gradlew assembleDebug

# 3. 기기 연결 & 설치
./gradlew installDebug

# 4. 로그 확인
adb logcat -s SEDS SEDS_Risk SEDS_Phone
```

---

## 🧪 테스트 방법 (1분)

### 필수 설정

1. **접근성 서비스 켜기**
   ```
   설정 → 접근성 → SEDS → 켜기
   ```

2. **권한 허용**
   ```
   - 전화 상태 읽기 (READ_PHONE_STATE)
   - 접근성 서비스 (Accessibility Service)
   ```

### 테스트 시나리오

```
1. 누군가와 전화 통화 시작
   → 로그: "📞 통화 시작!"

2. 통화 중 은행 앱 실행 (예: KB국민은행)
   → 로그: "🏦 은행앱: true"
   → 로그: "📊 위험도: 80/100"

3. 이체 화면 이동
   → 로그: "💰 이체화면: true"
   → 로그: "📊 위험도: 130/100"

4. 확인 버튼 클릭
   → 로그: "🔴🔴🔴 인터락 발동!"
   → 전체 화면 빨간 경고 표시
   → 10초 후 버튼 활성화
```

---

## 🐛 문제 해결 (1분)

### 로그가 안 나와요

```bash
# 로그캣 필터 확인
adb logcat -s SEDS SEDS_Risk SEDS_Phone

# 앱 재시작
adb shell am force-stop com.seds.app
adb shell am start -n com.seds.app/.MainActivity
```

### 접근성 서비스가 작동 안 해요

```bash
# 설정 확인
adb shell settings get secure enabled_accessibility_services

# 강제 활성화 (테스트용)
adb shell settings put secure enabled_accessibility_services \
  com.seds.app/.service.SedsAccessibilityService
```

### 은행 앱이 감지 안 돼요

```kotlin
// SedsAccessibilityService.kt에 추가
private val BANK_PACKAGES = setOf(
    "com.wooribank.smart",
    "com.your.bank.package",  // ← 여기에 추가
)
```

패키지명 확인:
```bash
# 은행 앱 실행 후
adb shell dumpsys window | grep mCurrentFocus
```

---

## 📝 코드 수정 팁

### 위험도 임계값 조정

```kotlin
// RiskScoreEngine.kt
fun getCurrentState(): RiskState {
    return when (currentScore) {
        in 0..40 -> RiskState.S0_NORMAL      // ← 이 값 조정
        in 41..60 -> RiskState.S1_MONITORING
        in 61..80 -> RiskState.S2_SUSPICIOUS
        else -> RiskState.S3_CRITICAL
    }
}
```

### 쿨다운 시간 변경

```kotlin
// InterlockActivity.kt
countdown = object : CountDownTimer(10000, 1000) {  // ← 10000 = 10초
    // ...
}
```

### 디바운스 시간 조정

```kotlin
// SedsAccessibilityService.kt
private fun blockNow(reason: String) {
    val now = System.currentTimeMillis()
    if (now - lastBlockAt < 3000) return  // ← 3초 디바운스
    // ...
}
```

---

## 📊 주요 로그 패턴

### 정상 흐름
```
I/SEDS: 🚀 SEDS v1.0 - Decision Interlock Active ✅
W/SEDS_Phone: 📞 통화 시작!
I/SEDS_Risk: 📞 통화: true
W/SEDS_Risk: 📊 위험도: 30/100 상태:S0_NORMAL
```

### 인터락 발동
```
I/SEDS_Risk: 🏦 은행앱: true
W/SEDS_Risk: 📊 위험도: 80/100 상태:S2_SUSPICIOUS
I/SEDS_Risk: 💰 이체화면: true
W/SEDS_Risk: 📊 위험도: 130/100 상태:S3_CRITICAL
E/SEDS: 🔴🔴🔴 인터락 발동! 이유: 이체 확인
```

---

## 🎯 다음에 뭘 해야 하나요?

### 지금 바로 (v1.0 완성)

1. ✅ **실제 기기 테스트** - 주요 은행 앱 3개 이상
2. ✅ **로그 분석** - 오탐/미탐 확인
3. ✅ **임계값 튜닝** - 사용자 피드백 반영

### 다음 스프린트 (v1.1 - 1개월)

1. 🔜 **Cross-Session Lock** - 재부팅 후에도 인터락 유지
2. 🔜 **UI 개선** - Jetpack Compose 전환
3. 🔜 **통계 화면** - 차단 히스토리 표시

### Phase 2 (v2.0 - 3개월)

1. 🔜 **온디바이스 AI** - TensorFlow Lite 통합
2. 🔜 **증거 보관함** - Decision Blackbox
3. 🔜 **이중 잠금** - 서버 연동

---

## 📚 더 자세한 정보

| 문서 | 내용 | 언제 보나요? |
|------|------|-------------|
| `01_Complete_Implementation.md` | **전체 코드 + 상세 설명** | 👈 지금 바로! |
| `02_Architecture_Patent.md` | 특허 기반 아키텍처 | 깊이 있는 이해 필요할 때 |
| `03_Development_Roadmap.md` | 개발 로드맵 (1년) | 스프린트 계획 시 |
| `04_Architecture_Diagrams.md` | 시각적 다이어그램 | 전체 구조 파악 시 |

---

## 💡 핵심 포인트 (꼭 기억하세요!)

### 1️⃣ 접근성 서비스 = 핵심 엔진
```kotlin
SedsAccessibilityService ← 모든 것이 여기서 시작
```

### 2️⃣ 위험도는 누적 점수
```
통화(30) + 은행(30) + 보너스(20) + 이체(50) = 130점
```

### 3️⃣ 상태 전이는 자동
```
점수만 바뀌면 → RiskScoreEngine이 자동으로 상태 변경
```

### 4️⃣ 인터락 = 물리적 차단
```
화면 띄우기 + 뒤로가기 = 사용자가 송금 못함
```

### 5️⃣ 로그 = 디버깅의 핵심
```
adb logcat -s SEDS SEDS_Risk SEDS_Phone
```

---

## 🎓 학습 경로

### 초급 (1일차)
1. ✅ 이 문서 읽기 (지금!)
2. ✅ 앱 빌드 & 실행
3. ✅ 로그 확인하면서 테스트

### 중급 (2-3일차)
1. 📖 `01_Complete_Implementation.md` 정독
2. 🔧 임계값 조정해보기
3. 🏦 다른 은행 앱 추가해보기

### 고급 (1주차)
1. 🏗️ `02_Architecture_Patent.md` 이해
2. 💻 Cross-Session Lock 구현 시작
3. 🧪 통합 테스트 작성

---

## 🔗 바로가기

- **전체 코드**: `01_Complete_Implementation.md`
- **아키텍처**: `02_Architecture_Patent.md`
- **로드맵**: `03_Development_Roadmap.md`
- **프로젝트 루트**: `../README.md`

---

**준비됐나요? 이제 `01_Complete_Implementation.md`를 열어서 실제 코딩을 시작하세요!** 🚀

---

**작성**: Claude (Anthropic)  
**업데이트**: 2026-02-07  
**소요 시간**: 5분
