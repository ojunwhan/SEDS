# SEDS 개발 로드맵 및 구현 우선순위

## 📅 전체 일정 개요

```
Phase 1: MVP (1-3개월)     →  Phase 2: PoC (4-6개월)    →  Phase 3: B2B (7-12개월)
├─ 핵심 인터락 엔진          ├─ AI 엔진 통합              ├─ 이중 잠금 플랫폼
├─ 기본 상태 머신            ├─ 증거 보관함               ├─ Enterprise 배포
└─ Accessibility Service    └─ 온디바이스 최적화         └─ 금융기관 연동
```

---

## 🎯 Phase 1: MVP 개발 (1-3개월)

### 목표
- **베타 사용자 5만명** 확보
- 실제 사기 시나리오 **데이터 수집**
- 핵심 인터락 메커니즘 **검증**

### 우선순위 1: 핵심 인터락 엔진 (1개월)

#### Week 1-2: 감지부 (110) 구현

```kotlin
// 구현 목록
✅ PhoneContextDetector (통화 감지)
✅ AppContextDetector (앱 전환 감지)
✅ EventIntegrationProcessor (이벤트 통합)

// 주요 작업
1. TelephonyManager 활용 통화 상태 감지
2. UsageStatsManager로 포그라운드 앱 추적
3. 이벤트 시퀀스 시간적 분석 로직

// 테스트 시나리오
- 통화 중 은행 앱 실행 감지
- 통화 중 권한 설정 화면 진입 감지
- 이벤트 히스토리 5분 윈도우 유지
```

#### Week 3: 위험도 산출부 (120) 구현

```kotlin
// 구현 목록
✅ RuleBasedScorer (규칙 기반 점수)
⏳ AIBasedScorer (초기에는 Placeholder)

// 규칙 정의
1. 통화 + 은행 앱 = 50점
2. 통화 + 원격제어 = 70점
3. 통화 + 권한 설정 = 60점
4. 새벽 시간대 = +20점
5. 앱 전환 빈도 높음 = +10점

// 임계값 설정
- 20점: S1 감시 상태
- 50점: S2 의심 상태
- 80점: S3 인터락 상태
```

#### Week 4: 인터락 제어부 (130) 구현

```kotlin
// 구현 목록
✅ StateTransitionManager (상태 전이)
✅ InterlockController (인터락 제어)
✅ CrossSessionLockStore (영구 보호)

// 핵심 기능
1. 5단계 상태 머신 (S0→S1→S2→S3→S4)
2. UI 레이어 오버레이 생성
3. 터치 이벤트 가로채기
4. SharedPreferences 기반 상태 저장

// 테스트
- 앱 재시작 후 인터락 복원
- 재부팅 후 인터락 복원
- 24시간 후 자동 해제
```

### 우선순위 2: InterlockActivity (전체 화면 경고)

```kotlin
// Week 5 구현
✅ 전체 화면 빨간 배경
✅ FLAG_SHOW_WHEN_LOCKED (잠금화면 위)
✅ FLAG_TURN_SCREEN_ON (화면 켜기)
✅ 큰 경고 아이콘 및 텍스트
✅ [통화 계속하기] / [신고하기] 버튼

// 디자인 원칙
- 압박감 있는 시각적 경고
- 단순하고 큰 버튼 (고령층 고려)
- 명확한 메시지
```

### 우선순위 3: MainActivity (메인 화면)

```kotlin
// Week 6 구현
✅ Jetpack Compose UI
✅ 서비스 활성화 상태 표시
✅ 최근 통화 기록 (위험도 표시)
✅ 통계 카드
✅ 설정 화면

// 주요 화면
1. 홈: 보호 상태, 오늘의 통계
2. 기록: 위험 감지 히스토리
3. 설정: 보호 모드 on/off, 쿨다운 시간
```

### 우선순위 4: 권한 복구부 (140)

```kotlin
// Week 7-8 구현
✅ TimeBasedRecovery (시간 경과)
✅ UserReauthentication (재인증)
⏳ ExternalApprovalRecovery (외부 승인은 Phase 2)

// 기본 복구 조건
1. 30분 쿨다운 (조정 가능)
2. PIN/생체 인증
```

### Phase 1 완료 체크리스트

```
[ ] 핵심 컴포넌트
  [✅] 감지부 (110)
  [✅] 위험도 산출부 (120) - 규칙 기반
  [✅] 인터락 제어부 (130)
  [✅] 권한 복구부 (140) - 시간/재인증
  [✅] SedsAccessibilityService
  [✅] InterlockActivity
  [✅] MainActivity

[ ] 기능 테스트
  [✅] 통화 중 은행 앱 → 인터락 발동
  [✅] 앱 재시작 → 인터락 유지
  [✅] 30분 경과 → 자동 해제
  [✅] PIN 인증 → 즉시 해제

[ ] 배포 준비
  [✅] Google Play Console 등록
  [✅] 베타 테스트 그룹 모집
  [✅] 개인정보 처리방침
  [✅] 서비스 약관
```

---

## 🧠 Phase 2: AI 통합 및 PoC (4-6개월)

### 목표
- **PoC 3건** 완료 (금융기관·통신사)
- **온디바이스 AI** 실전 투입
- **증거 보관함** 시스템 구축

### 우선순위 1: 온디바이스 AI 엔진 (4-5개월)

```kotlin
// 구현 목록
✅ TFLite 엔진 통합
✅ MediaPipe 파이프라인
✅ Whisper STT (음성 인식)
✅ SelectiveTrigger (배터리 최적화)

// AI 모델 개발
1. Phase 1 데이터로 초기 모델 학습
   - Input: 이벤트 시퀀스 (50개 특징)
   - Output: 위험도 (0.0~1.0)
   
2. TFLite로 변환 및 양자화
   - 모델 크기: <5MB
   - 추론 시간: <100ms
   
3. 온디바이스 배포
   - assets/phishing_detection_model.tflite
   - 주기적 모델 업데이트 (앱 업데이트 통해)

// Selective Trigger 로직
- 규칙 점수 <40: AI 잠듦 (배터리 절약)
- 규칙 점수 40-80: AI 깨어남 (추가 분석)
- 규칙 점수 >80: AI 전력 분석

// 성능 목표
- Precision: 75% (오탐 최소화)
- Recall: 70% (놓치지 않기)
- 배터리 소모: <3% (24시간 사용 시)
```

### 우선순위 2: 증거 보관함 (Evidence Vault)

```kotlin
// Week 16-18 구현
✅ EvidenceVault (선별 기록)
✅ TimelineBuilder (타임라인 생성)
✅ WhisperSTT (음성 인식)
✅ EvidencePackage (증거 패키지)

// 핵심 기능
1. 위험도 60점 이상일 때만 녹음 시작
2. 사용자 동의 팝업 (최초 1회)
3. STT로 대화 내용 문자화
4. 핵심 키워드 추출
   - "검찰청", "금융감독원", "안전계좌"
   - "지금 당장", "긴급", "송금"
5. 타임라인 생성
   - 통화 시작 시각
   - 은행 앱 실행 시각
   - 송금 시도 시각
   - 인터락 발동 시각

// 개인정보 보호
- 녹음 파일: 단말 내부 보안 저장소
- 서버 전송: 사용자 명시적 동의 후에만
- 자동 삭제: 7일 후 (조정 가능)
```

### 우선순위 3: PoC 준비

```kotlin
// Week 19-24
[ ] PoC 타깃 선정
  - 중소 은행 1곳
  - 지역 통신사 1곳
  - 보험사 1곳

[ ] PoC 환경 구축
  - MDM 연동 테스트
  - 이중 잠금 프로토타입
  - 관리자 대시보드

[ ] PoC 실행
  - 50-100명 파일럿 그룹
  - 3개월 운영
  - 데이터 수집 및 분석

[ ] 성과 지표
  - 사기 개입 성공률: >70%
  - 오탐률: <15%
  - 사용자 만족도: >70%
```

---

## 🏢 Phase 3: B2B 확장 (7-12개월)

### 목표
- **대형 은행 2곳** 계약
- **이중 잠금 플랫폼** 완성
- **Enterprise 배포** 인프라

### 우선순위 1: 이중 잠금 플랫폼

```kotlin
// Week 25-32 구현
✅ DoubleLockPlatform (양방향 동기화)
✅ DeviceLock (단말 잠금)
✅ ServerLock (서버 연동)
✅ ClosedLoopSystem (우회 방지)

// 아키텍처
┌─────────────────────────────────────────┐
│         SEDS 앱 (단말)                   │
│  ┌────────────────────────────────┐     │
│  │  InterlockController           │     │
│  │  - 위험 감지 → 인터락 발동      │     │
│  │  - 서버에 잠금 요청 전송        │     │
│  └────────────────────────────────┘     │
└──────────────┬──────────────────────────┘
               │ HTTPS API
               ↓
┌─────────────────────────────────────────┐
│      SEDS 서버 (금융기관 연동)           │
│  ┌────────────────────────────────┐     │
│  │  ServerLockAPI                 │     │
│  │  - 단말 요청 수신               │     │
│  │  - 은행 API 호출 (송금 차단)    │     │
│  └────────────────────────────────┘     │
└──────────────┬──────────────────────────┘
               │ Banking API
               ↓
┌─────────────────────────────────────────┐
│        은행 Core Banking System         │
│  - 고객 계좌 송금 기능 비활성화          │
│  - 인터락 해제 전까지 거래 차단          │
└─────────────────────────────────────────┘

// API 설계
POST /api/v1/lock/activate
{
  "userId": "user123",
  "reason": "Voice phishing suspected",
  "riskScore": 85,
  "timestamp": 1707300000000
}

POST /api/v1/lock/deactivate
{
  "userId": "user123",
  "recoveryCondition": {
    "type": "TIME_BASED",
    "elapsed": 1800000
  }
}

GET /api/v1/lock/status/{userId}
Response: {
  "isLocked": true,
  "lockedAt": 1707300000000,
  "reason": "Voice phishing suspected"
}
```

### 우선순위 2: Enterprise 기능

```kotlin
// Week 33-40
✅ DeviceAdminReceiver (Device Owner 권한)
✅ 중앙 관리 콘솔 (Web)
✅ 정책 설정 API
✅ 대시보드 및 통계

// Enterprise 전용 기능
1. 정책 중앙 관리
   - 인터락 임계값 설정
   - 쿨다운 시간 설정
   - 복구 조건 설정
   
2. 실시간 모니터링
   - 조직 내 위험 이벤트 현황
   - 인터락 발동 건수
   - 피해 방지 통계
   
3. 증거 수집 (법적 대응)
   - 증거 패키지 자동 수집
   - 수사 기관 제출용 리포트
   - 타임라인 시각화

4. 사용자 그룹 관리
   - 고위험군 (고령층) 강화 보호
   - VIP 고객 맞춤 정책
```

### 우선순위 3: 금융기관 연동

```kotlin
// Week 41-48
[ ] 은행 Core Banking 연동
  - KB국민은행 API 연동
  - 신한은행 API 연동
  
[ ] FDS 연동
  - 기존 FDS와 SEDS 데이터 공유
  - 위험 점수 상호 참조
  
[ ] 인증서 기반 보안 통신
  - mTLS (Mutual TLS)
  - API Key + JWT
  
[ ] SLA 보장
  - 99.9% 가용성
  - 응답 시간 <500ms
```

---

## 🔧 기술 부채 관리

### Phase 1 → Phase 2 전환 시 정리

```kotlin
// 리팩토링 목록
[ ] 모듈화
  - Core 모듈 분리 (재사용 가능)
  - UI 모듈 분리
  - Data 모듈 분리
  
[ ] 의존성 주입
  - Hilt 도입
  - ViewModel 정리
  
[ ] 테스트 커버리지
  - Unit Test: >80%
  - Integration Test: >60%
  
[ ] 코드 정리
  - Kotlin Lint
  - Detekt
  - Code Review
```

### Phase 2 → Phase 3 전환 시 정리

```kotlin
[ ] 성능 최적화
  - 메모리 누수 제거
  - 배터리 소모 최소화
  - 네트워크 효율화
  
[ ] 보안 강화
  - ProGuard/R8 난독화
  - API 암호화
  - Certificate Pinning
  
[ ] 문서화
  - API 문서 (Swagger)
  - 아키텍처 문서 업데이트
  - 운영 매뉴얼
```

---

## 📊 성공 지표 (KPI)

### Phase 1 (MVP)
| 지표 | 목표 | 측정 방법 |
|------|------|----------|
| 베타 사용자 | 5만명 | Google Play Console |
| 앱 크래시율 | <1% | Firebase Crashlytics |
| 사기 감지 건수 | >100건 | 내부 로그 |
| 오탐률 | <20% | 사용자 피드백 |

### Phase 2 (PoC)
| 지표 | 목표 | 측정 방법 |
|------|------|----------|
| PoC 완료 | 3건 | 계약서 |
| AI 정확도 | >75% | 테스트 데이터셋 |
| 사기 개입 성공률 | >70% | PoC 실증 |
| 증거 활용률 | >30% | 신고 건수 |

### Phase 3 (B2B)
| 지표 | 목표 | 측정 방법 |
|------|------|----------|
| B2B 계약 | 2건 | 대형 은행 |
| 피해액 감소 | >30% | 금융당국 통계 |
| 시장 점유율 | >10% | 업계 조사 |
| 연 매출 | >50억 | 재무제표 |

---

## 🚨 리스크 관리

### 기술 리스크

```
리스크: Google Play 정책 변경 (Accessibility Service 제한)
완화 전략: 이중 트랙 배포 (Play Store + MDM)
대응 계획: Phase 1부터 MDM 버전 동시 개발

리스크: 배터리 소모 과다
완화 전략: Selective Trigger, WorkManager 최적화
대응 계획: 배터리 벤치마크 지속 모니터링

리스크: AI 모델 정확도 미달
완화 전략: 규칙 기반 점수 병행, 점진적 AI 비중 증가
대응 계획: 최소 1만 건 실제 데이터 확보 후 모델 배포
```

### 사업 리스크

```
리스크: PoC 지연
완화 전략: 중소 기관 먼저 공략, 병렬 진행
대응 계획: 정부 과제 활용하여 시간 확보

리스크: 금융기관 연동 난항
완화 전략: 표준 API 제안, 컨설팅 지원
대응 계획: 통신사 우선 계약으로 레퍼런스 확보

리스크: 경쟁사 출현
완화 전략: 특허 방어벽, 데이터 선점
대응 계획: Phase 2까지 기술 격차 확보
```

---

## 📅 마일스톤 타임라인

```
2026년 2월 (현재)
├─ [✅] 아키텍처 설계 완료
├─ [✅] 특허 출원 완료
└─ [ ] 개발 착수

2026년 3-5월 (Phase 1)
├─ [ ] Week 1-2: 감지부
├─ [ ] Week 3: 위험도 산출부
├─ [ ] Week 4: 인터락 제어부
├─ [ ] Week 5: InterlockActivity
├─ [ ] Week 6: MainActivity
├─ [ ] Week 7-8: 권한 복구부
├─ [ ] Week 9-10: 통합 테스트
├─ [ ] Week 11-12: 베타 출시
└─ [⏱️] 베타 사용자 5만명 확보

2026년 6-8월 (Phase 2-1)
├─ [ ] AI 모델 개발
├─ [ ] TFLite 통합
├─ [ ] Selective Trigger
└─ [ ] 온디바이스 최적화

2026년 9-11월 (Phase 2-2)
├─ [ ] 증거 보관함
├─ [ ] WhisperSTT 통합
├─ [ ] PoC 3건 진행
└─ [ ] 실증 데이터 수집

2026년 12월-2027년 3월 (Phase 3-1)
├─ [ ] 이중 잠금 플랫폼
├─ [ ] Enterprise 기능
├─ [ ] 중앙 관리 콘솔
└─ [ ] 금융기관 연동

2027년 4-6월 (Phase 3-2)
├─ [ ] 대형 은행 2곳 계약
├─ [ ] 전국 배포 준비
├─ [ ] 운영 인프라 구축
└─ [ ] 시장 점유율 확대
```

---

## 🎓 팀 구성 및 역할

### Phase 1 (5명)
- **팀장** (1명): 전체 아키텍처, 기술 의사결정
- **Android 개발자** (2명): 핵심 엔진, UI
- **백엔드 개발자** (1명): API, 데이터 수집
- **QA** (1명): 테스트, 사용자 피드백

### Phase 2 (10명)
- Phase 1 팀 (5명)
- **AI/ML 엔지니어** (2명): 모델 개발, 최적화
- **보안 전문가** (1명): 취약점 분석, 침투 테스트
- **데이터 과학자** (1명): 데이터 분석, 패턴 연구
- **UI/UX 디자이너** (1명): 사용자 경험 개선

### Phase 3 (20명)
- Phase 2 팀 (10명)
- **B2B 영업** (3명): 금융기관 계약
- **고객 성공** (2명): PoC 지원, 교육
- **DevOps** (2명): 인프라, 모니터링
- **법무/컴플라이언스** (1명): 규제 대응
- **마케팅** (2명): 홍보, 브랜딩

---

## 📚 학습 및 연구

### Phase 1 필수 학습
```
[ ] Android Accessibility Service
  - 공식 문서 숙독
  - 샘플 코드 분석
  - 권한 정책 이해

[ ] Jetpack Compose
  - Compose UI 기초
  - State Management
  - Navigation

[ ] Kotlin Coroutines & Flow
  - 비동기 처리 패턴
  - Flow 연산자
  - StateFlow/SharedFlow
```

### Phase 2 필수 학습
```
[ ] TensorFlow Lite
  - 모델 변환
  - 양자화 기법
  - 온디바이스 최적화

[ ] MediaPipe
  - 파이프라인 구성
  - 커스텀 솔루션

[ ] 음성 처리
  - Whisper 모델
  - STT 최적화
```

### Phase 3 필수 학습
```
[ ] Enterprise Android
  - Device Owner 권한
  - MDM 연동
  - 정책 관리

[ ] 금융 보안
  - Core Banking 이해
  - FDS 연동
  - 금융 규제 (전자금융감독규정)
```

---

**문서 버전**: 1.0  
**작성일**: 2026-02-07  
**작성자**: Claude (Anthropic)  
**검토자**: 형님 (Lingora)
