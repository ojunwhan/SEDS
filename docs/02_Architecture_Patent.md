# SEDS 소프트웨어 아키텍처 설계서 v2.0
## (특허 기술 반영 버전)

## 📋 문서 정보
- **프로젝트명**: SEDS (Social Engineering Decision Shield)
- **버전**: v2.0 (특허 기술 통합)
- **작성일**: 2026-02-07
- **특허 출원**: 의사결정 인터락 (Decision Interlock)
- **문서 목적**: 특허 명세서 기반 실제 구현 아키텍처 정의

---

## 🎯 시스템 개요

### 프로젝트 정의
SEDS는 **의사결정 인터락(Decision Interlock)** 특허 기술을 기반으로, 사회공학적 공격 상황에서 사용자의 핵심 의사결정 권한을 일시적으로 제한하고, 사전 설정된 조건이 충족될 때만 권한을 복구하는 의사결정 통제 플랫폼입니다.

### 핵심 차별점 (특허 기술 기반)
1. **실시간 의사결정 개입** - 송금 버튼이 눌리는 그 순간을 물리적으로 차단
2. **이중 잠금 시스템** - 단말 + 서버 양방향 동기화로 우회 불가능
3. **Cross-Session Lock** - 앱 재시작/재부팅 후에도 보호 상태 유지
4. **온디바이스 AI** - 개인정보 외부 유출 없이 단말 내부에서 실시간 분석
5. **증거 보관함** - Decision Blackbox를 통한 법적 증거 확보

---

## 🏗️ 전체 시스템 아키텍처 (특허 기반)

### 아키텍처 패턴
**의사결정 인터락 플랫폼 (Patent-driven Architecture)**

```
┌─────────────────────────────────────────────────────────────────┐
│                     Presentation Layer                          │
│  ┌────────────────┐  ┌────────────────┐  ┌────────────────┐   │
│  │  MainActivity  │  │ InterlockScreen│  │  EvidenceViewer│   │
│  │  (메인 화면)    │  │  (경고/차단)    │  │  (증거 보관함)  │   │
│  └────────────────┘  └────────────────┘  └────────────────┘   │
└─────────────────────────────────────────────────────────────────┘
                              ↕
┌─────────────────────────────────────────────────────────────────┐
│              🔐 CORE: 의사결정 인터락 엔진 (특허)                │
│  ┌──────────────────────────────────────────────────────────┐  │
│  │  100: 의사결정 인터락 플랫폼 (Decision Interlock Platform)│  │
│  ├──────────────────────────────────────────────────────────┤  │
│  │  110: 감지부 (Detection Layer)                           │  │
│  │   - 210: 통화 컨텍스트 감지부                            │  │
│  │   - 220: 애플리케이션 컨텍스트 감지부                    │  │
│  │   - 230: 이벤트 통합 처리부                              │  │
│  ├──────────────────────────────────────────────────────────┤  │
│  │  120: 위험도 산출부 (Risk Scoring Engine)                │  │
│  │   - 규칙 기반 점수 (Rule-based Score)                    │  │
│  │   - AI 모델 기반 점수 (ML-based Score)                   │  │
│  │   - 멀티 신호 융합 (Multi-signal Fusion)                 │  │
│  ├──────────────────────────────────────────────────────────┤  │
│  │  130: 인터락 제어부 (Interlock Controller)               │  │
│  │   - 상태 머신 (State Machine: S0→S1→S2→S3→S4)          │  │
│  │   - 400: 결정 객체 제어 계층                             │  │
│  │   - 430: 결정 실행 차단부 (UI Layer Interception)        │  │
│  │   - Cross-Session Lock (영구 보호)                       │  │
│  ├──────────────────────────────────────────────────────────┤  │
│  │  140: 권한 제한 처리부 (Authority Recovery Layer)        │  │
│  │   - 510: 시간 경과 기반 복구부                           │  │
│  │   - 520: 외부 승인 기반 복구부                           │  │
│  │   - 600: 사용자 재인증 계층                              │  │
│  └──────────────────────────────────────────────────────────┘  │
└─────────────────────────────────────────────────────────────────┘
                              ↕
┌─────────────────────────────────────────────────────────────────┐
│                    🧠 AI & Data Layer                           │
│  ┌─────────────┐  ┌─────────────┐  ┌─────────────┐            │
│  │ On-device   │  │  Evidence   │  │ Double Lock │            │
│  │    AI       │  │   Vault     │  │  Platform   │            │
│  │             │  │             │  │             │            │
│  │- TFLite    │  │- Blackbox  │  │- 단말 Lock │            │
│  │- MediaPipe │  │- Timeline  │  │- 서버 Lock │            │
│  │- Whisper   │  │- STT Log   │  │- 양방향 동기│            │
│  └─────────────┘  └─────────────┘  └─────────────┘            │
└─────────────────────────────────────────────────────────────────┘
```

---

## 📦 특허 명세서 기반 모듈 구조

### 패키지 구조 (특허 번호 매핑)
```
com.seds.app/
├── core/                                    # 핵심 인터락 엔진
│   ├── interlock/
│   │   ├── DecisionInterlockPlatform.kt    # 100: 의사결정 인터락 플랫폼
│   │   ├── DetectionLayer.kt               # 110: 감지부
│   │   ├── RiskScoringEngine.kt            # 120: 위험도 산출부
│   │   ├── InterlockController.kt          # 130: 인터락 제어부
│   │   └── AuthorityRecoveryLayer.kt       # 140: 권한 제한 처리부
│   │
│   ├── detector/                            # 200: 이벤트 입력 계층
│   │   ├── PhoneContextDetector.kt         # 210: 통화 컨텍스트 감지부
│   │   ├── AppContextDetector.kt           # 220: 애플리케이션 컨텍스트 감지부
│   │   └── EventIntegrationProcessor.kt    # 230: 이벤트 통합 처리부
│   │
│   ├── state/                               # 상태 머신
│   │   ├── InterlockState.kt               # S0~S4 상태 정의
│   │   └── StateTransitionManager.kt       # 상태 전이 관리
│   │
│   ├── decision/                            # 400: 결정 객체 제어 계층
│   │   ├── DecisionObject.kt               # 결정 객체 인터페이스
│   │   ├── FinancialDecisionObject.kt      # 410: 금융 관련 결정 객체
│   │   ├── SystemPermissionObject.kt       # 420: 시스템 권한 관련 결정 객체
│   │   └── DecisionExecutionBlocker.kt     # 430: 결정 실행 차단부
│   │
│   └── recovery/                            # 500: 권한 복구 계층
│       ├── TimeBasedRecovery.kt            # 510: 시간 경과 기반 복구부
│       ├── ExternalApprovalRecovery.kt     # 520: 외부 승인 기반 복구부
│       └── UserReauthentication.kt         # 600: 사용자 재인증 계층
│
├── service/
│   └── SedsAccessibilityService.kt         # 접근성 서비스 (핵심)
│
├── ai/                                      # 온디바이스 AI
│   ├── TFLiteEngine.kt                     # TensorFlow Lite 엔진
│   ├── MediaPipeProcessor.kt               # Google MediaPipe
│   ├── WhisperSTT.kt                       # Whisper STT (음성 인식)
│   └── SelectiveTrigger.kt                 # 선별적 활성화
│
├── evidence/                                # 증거 보관함
│   ├── EvidenceVault.kt                    # Decision Blackbox
│   ├── TimelineBuilder.kt                  # 타임라인 생성
│   └── EvidencePackage.kt                  # 증거 패키지
│
├── doublelock/                              # 이중 잠금 플랫폼
│   ├── DeviceLock.kt                       # 단말 잠금
│   ├── ServerLock.kt                       # 서버 잠금
│   └── ClosedLoopSystem.kt                 # 양방향 동기화
│
├── ui/
│   ├── main/
│   │   └── MainActivity.kt
│   ├── interlock/
│   │   └── InterlockActivity.kt            # 전체 화면 경고
│   ├── evidence/
│   │   └── EvidenceViewerActivity.kt       # 증거 보관함 뷰어
│   └── theme/
│
└── data/
    ├── model/
    │   ├── CallData.kt
    │   ├── RiskScore.kt
    │   ├── InterlockLog.kt
    │   └── EvidenceRecord.kt
    └── repository/
        ├── InterlockRepository.kt
        └── EvidenceRepository.kt
```

---

## 🔧 핵심 컴포넌트 상세 설계 (특허 청구항 구현)

### 1. 의사결정 인터락 플랫폼 (100)

**특허 청구항 1 구현**

```kotlin
/**
 * 100: 의사결정 인터락 플랫폼
 * 
 * 특허 청구항 1:
 * 사회공학적 공격 상황에서 사용자 의사결정 권한을 통제하기 위한 
 * 의사결정 인터락 플랫폼
 */
class DecisionInterlockPlatform(
    private val context: Context
) {
    // 110: 감지부
    private val detectionLayer = DetectionLayer(context)
    
    // 120: 위험도 산출부
    private val riskScoringEngine = RiskScoringEngine()
    
    // 130: 인터락 제어부
    private val interlockController = InterlockController(context)
    
    // 140: 권한 제한 처리부
    private val authorityRecoveryLayer = AuthorityRecoveryLayer()
    
    /**
     * 플랫폼 초기화
     */
    fun initialize() {
        setupDetectionLayer()
        setupInterlockController()
        setupRecoveryLayer()
    }
    
    /**
     * 실시간 모니터링 시작
     */
    suspend fun startMonitoring() = coroutineScope {
        // 이벤트 감지 시작
        launch { detectionLayer.startDetection() }
        
        // 위험도 실시간 산출
        launch { 
            detectionLayer.eventFlow.collect { event ->
                val riskScore = riskScoringEngine.calculate(event)
                handleRiskScore(riskScore)
            }
        }
    }
    
    /**
     * 위험도에 따른 인터락 제어
     */
    private fun handleRiskScore(riskScore: RiskScore) {
        when {
            riskScore.value >= THRESHOLD_HIGH -> {
                // S3: 의사결정 인터락 상태 진입
                interlockController.activateInterlock(riskScore)
            }
            riskScore.value >= THRESHOLD_MEDIUM -> {
                // S2: 의심 상태 진입
                interlockController.enterSuspiciousState()
            }
            riskScore.value >= THRESHOLD_LOW -> {
                // S1: 감시 상태 진입
                interlockController.enterMonitoringState()
            }
        }
    }
    
    companion object {
        private const val THRESHOLD_LOW = 20
        private const val THRESHOLD_MEDIUM = 50
        private const val THRESHOLD_HIGH = 80
    }
}
```

---

### 2. 감지부 (110) - 청구항 2 구현

```kotlin
/**
 * 110: 감지부
 * 
 * 청구항 2:
 * 통화 상태를 감지하는 통화 컨텍스트 감지부(210),
 * 애플리케이션 실행 상태를 감지하는 애플리케이션 컨텍스트 감지부(220),
 * 및 복수의 컨텍스트를 통합 처리하는 이벤트 통합 처리부(230)
 */
class DetectionLayer(private val context: Context) {
    
    // 210: 통화 컨텍스트 감지부
    private val phoneContextDetector = PhoneContextDetector(context)
    
    // 220: 애플리케이션 컨텍스트 감지부
    private val appContextDetector = AppContextDetector(context)
    
    // 230: 이벤트 통합 처리부
    private val eventIntegrationProcessor = EventIntegrationProcessor()
    
    // 이벤트 플로우
    private val _eventFlow = MutableSharedFlow<IntegratedEvent>()
    val eventFlow: SharedFlow<IntegratedEvent> = _eventFlow.asSharedFlow()
    
    /**
     * 감지 시작
     */
    suspend fun startDetection() = coroutineScope {
        // 통화 컨텍스트 감지
        launch {
            phoneContextDetector.detectPhoneState().collect { phoneEvent ->
                processEvent(phoneEvent)
            }
        }
        
        // 앱 컨텍스트 감지
        launch {
            appContextDetector.detectAppState().collect { appEvent ->
                processEvent(appEvent)
            }
        }
    }
    
    /**
     * 이벤트 통합 처리
     */
    private suspend fun processEvent(event: ContextEvent) {
        // 230: 이벤트 통합 처리부에서 여러 신호 융합
        val integratedEvent = eventIntegrationProcessor.integrate(event)
        _eventFlow.emit(integratedEvent)
    }
}

/**
 * 210: 통화 컨텍스트 감지부
 */
class PhoneContextDetector(private val context: Context) {
    
    fun detectPhoneState(): Flow<PhoneContextEvent> = callbackFlow {
        val telephonyManager = context.getSystemService(Context.TELEPHONY_SERVICE) 
            as TelephonyManager
        
        val phoneStateListener = object : PhoneStateListener() {
            override fun onCallStateChanged(state: Int, phoneNumber: String?) {
                val event = when (state) {
                    TelephonyManager.CALL_STATE_RINGING -> {
                        PhoneContextEvent.IncomingCall(phoneNumber)
                    }
                    TelephonyManager.CALL_STATE_OFFHOOK -> {
                        PhoneContextEvent.CallStarted(phoneNumber)
                    }
                    TelephonyManager.CALL_STATE_IDLE -> {
                        PhoneContextEvent.CallEnded
                    }
                    else -> null
                }
                
                event?.let { trySend(it) }
            }
        }
        
        telephonyManager.listen(phoneStateListener, PhoneStateListener.LISTEN_CALL_STATE)
        
        awaitClose {
            telephonyManager.listen(phoneStateListener, PhoneStateListener.LISTEN_NONE)
        }
    }
}

/**
 * 220: 애플리케이션 컨텍스트 감지부
 */
class AppContextDetector(private val context: Context) {
    
    fun detectAppState(): Flow<AppContextEvent> = callbackFlow {
        // 접근성 서비스를 통한 앱 전환 감지
        // (실제 구현은 AccessibilityService에서 수행)
        
        // 포그라운드 앱 모니터링
        val activityManager = context.getSystemService(Context.ACTIVITY_SERVICE) 
            as ActivityManager
        
        // 주기적으로 현재 실행 중인 앱 체크
        while (isActive) {
            val foregroundApp = getForegroundApp(activityManager)
            
            when {
                isBankingApp(foregroundApp) -> {
                    trySend(AppContextEvent.BankingAppActive(foregroundApp))
                }
                isRemoteControlApp(foregroundApp) -> {
                    trySend(AppContextEvent.RemoteControlAppActive(foregroundApp))
                }
                isPermissionSettingScreen() -> {
                    trySend(AppContextEvent.PermissionScreenActive)
                }
            }
            
            delay(1000) // 1초마다 체크
        }
        
        awaitClose { /* cleanup */ }
    }
    
    private fun isBankingApp(packageName: String): Boolean {
        val bankingApps = listOf(
            "com.kbstar.kbbank",      // KB국민은행
            "com.shinhan.sbanking",   // 신한은행
            "com.wooribank.smart",    // 우리은행
            "com.hanaskcard.android", // 하나은행
            // ... 더 많은 은행 앱
        )
        return packageName in bankingApps
    }
}

/**
 * 230: 이벤트 통합 처리부
 */
class EventIntegrationProcessor {
    
    // 최근 이벤트 히스토리 (시간적 순서 분석용)
    private val eventHistory = mutableListOf<ContextEvent>()
    
    /**
     * 청구항 3 구현:
     * 단일 이벤트가 아니라 이벤트 간 시간적 순서 및 조합 관계를 기반으로 통합
     */
    fun integrate(event: ContextEvent): IntegratedEvent {
        // 이벤트 히스토리에 추가
        eventHistory.add(event)
        
        // 최근 5분 이내 이벤트만 유지
        val cutoffTime = System.currentTimeMillis() - 5 * 60 * 1000
        eventHistory.removeAll { it.timestamp < cutoffTime }
        
        // 시간적 순서 및 조합 분석
        val pattern = analyzeEventPattern(eventHistory)
        
        return IntegratedEvent(
            currentEvent = event,
            pattern = pattern,
            eventSequence = eventHistory.toList(),
            timestamp = System.currentTimeMillis()
        )
    }
    
    /**
     * 이벤트 패턴 분석 (시간적 연쇄 관계)
     */
    private fun analyzeEventPattern(history: List<ContextEvent>): EventPattern {
        // 위험 패턴 감지
        return when {
            // 패턴 1: 통화 중 은행 앱 실행
            hasPhoneCallAndBankingApp(history) -> {
                EventPattern.CALL_BANKING_COMBINATION
            }
            
            // 패턴 2: 통화 중 원격제어 앱 설치
            hasPhoneCallAndRemoteApp(history) -> {
                EventPattern.CALL_REMOTE_COMBINATION
            }
            
            // 패턴 3: 통화 중 권한 설정 화면
            hasPhoneCallAndPermissionScreen(history) -> {
                EventPattern.CALL_PERMISSION_COMBINATION
            }
            
            else -> EventPattern.NORMAL
        }
    }
    
    private fun hasPhoneCallAndBankingApp(history: List<ContextEvent>): Boolean {
        val hasActiveCall = history.any { it is PhoneContextEvent.CallStarted }
        val hasBankingApp = history.any { it is AppContextEvent.BankingAppActive }
        return hasActiveCall && hasBankingApp
    }
}
```

---

### 3. 위험도 산출부 (120) - 청구항 3 구현

```kotlin
/**
 * 120: 위험도 산출부
 * 
 * 청구항 3:
 * 단일 이벤트가 아니라 이벤트 간 시간적 순서 및 조합 관계를 기반으로 
 * 위험도를 산출
 */
class RiskScoringEngine {
    
    // 규칙 기반 점수
    private val ruleBasedScorer = RuleBasedScorer()
    
    // AI 모델 기반 점수
    private val aiScorer = AIBasedScorer()
    
    /**
     * 위험도 계산 (규칙 + AI 융합)
     */
    fun calculate(event: IntegratedEvent): RiskScore {
        // 1. 규칙 기반 점수 (즉각 반응)
        val ruleScore = ruleBasedScorer.score(event)
        
        // 2. AI 기반 점수 (패턴 학습)
        val aiScore = if (ruleScore >= 40) {
            // Selective Trigger: 규칙 점수가 40점 이상일 때만 AI 활성화
            aiScorer.score(event)
        } else {
            0f
        }
        
        // 3. 가중 평균 (초기에는 규칙 중심, 점차 AI 비중 증가)
        val totalScore = (ruleScore * 0.7f) + (aiScore * 0.3f)
        
        return RiskScore(
            value = totalScore.toInt(),
            ruleBasedScore = ruleScore,
            aiBasedScore = aiScore,
            pattern = event.pattern,
            timestamp = System.currentTimeMillis()
        )
    }
}

/**
 * 규칙 기반 점수 산출
 */
class RuleBasedScorer {
    
    fun score(event: IntegratedEvent): Int {
        var score = 0
        
        // 패턴 기반 점수
        score += when (event.pattern) {
            EventPattern.CALL_BANKING_COMBINATION -> 50      // 통화 중 은행 앱
            EventPattern.CALL_REMOTE_COMBINATION -> 70       // 통화 중 원격제어
            EventPattern.CALL_PERMISSION_COMBINATION -> 60   // 통화 중 권한 설정
            EventPattern.NORMAL -> 0
        }
        
        // 시간대 점수 (새벽 시간 의심)
        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        if (hour in 0..5) {
            score += 20
        }
        
        // 이벤트 시퀀스 분석
        val sequenceScore = analyzeEventSequence(event.eventSequence)
        score += sequenceScore
        
        return score.coerceIn(0, 100)
    }
    
    private fun analyzeEventSequence(sequence: List<ContextEvent>): Int {
        var score = 0
        
        // 짧은 시간 내 여러 앱 전환 (급박한 상황)
        val appSwitches = sequence.count { it is AppContextEvent }
        if (appSwitches >= 3) {
            score += 10
        }
        
        // 권한 요청 빈도
        val permissionRequests = sequence.count { 
            it is AppContextEvent.PermissionScreenActive 
        }
        if (permissionRequests >= 2) {
            score += 15
        }
        
        return score
    }
}
```

---

### 4. 인터락 제어부 (130) - 청구항 4, 5 구현

```kotlin
/**
 * 130: 인터락 제어부
 * 
 * 청구항 4:
 * 위험도 변화에 따라 정상 상태(S0), 감시 상태(S1), 의심 상태(S2),
 * 의사결정 인터락 상태(S3) 및 권한 복구 대기 상태(S4) 중 어느 하나의 
 * 상태로 사용자 단말을 전이
 * 
 * 청구항 5:
 * 사용자 인터페이스 상의 입력 이벤트를 상위 레이어에서 가로채어 
 * 하위 애플리케이션으로 전달되지 않도록 함
 */
class InterlockController(private val context: Context) {
    
    // 현재 상태
    private var currentState: InterlockState = InterlockState.S0_NORMAL
    
    // 상태 전이 관리자
    private val stateTransitionManager = StateTransitionManager()
    
    // Cross-Session Lock 저장소
    private val crossSessionLockStore = CrossSessionLockStore(context)
    
    /**
     * 초기화 시 Cross-Session Lock 복원
     */
    fun initialize() {
        // 앱 재시작/재부팅 후에도 인터락 상태 복원
        val savedState = crossSessionLockStore.restoreLockState()
        if (savedState != null) {
            currentState = savedState
            // 인터락 상태였다면 즉시 재적용
            if (currentState == InterlockState.S3_INTERLOCK) {
                reapplyInterlock()
            }
        }
    }
    
    /**
     * 인터락 활성화 (S3 상태 진입)
     */
    fun activateInterlock(riskScore: RiskScore) {
        // 상태 전이: current → S3
        currentState = stateTransitionManager.transitionTo(
            from = currentState,
            to = InterlockState.S3_INTERLOCK,
            reason = "High risk detected: ${riskScore.value}"
        )
        
        // Cross-Session Lock 활성화 (영구 보호)
        crossSessionLockStore.saveLockState(currentState)
        
        // UI 레이어 인터락 적용
        applyUIInterlock()
        
        // 전체 화면 경고 표시
        showInterlockWarning(riskScore)
    }
    
    /**
     * 청구항 5 구현: UI 레이어 입력 가로채기
     */
    private fun applyUIInterlock() {
        // 최상위 레이어로 투명한 오버레이 윈도우 생성
        val overlayView = createInterlockOverlay()
        
        val windowManager = context.getSystemService(Context.WINDOW_SERVICE) 
            as WindowManager
        
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        )
        
        // 터치 이벤트 가로채기
        overlayView.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    // 결정 객체 영역 터치 시 차단
                    if (isDecisionObjectArea(event.x, event.y)) {
                        // 이벤트 소비 (하위로 전달 안 됨)
                        showBlockedMessage()
                        return@setOnTouchListener true
                    }
                }
            }
            false // 일반 터치는 통과
        }
        
        windowManager.addView(overlayView, params)
    }
    
    /**
     * 결정 객체 영역 판단
     * (송금 버튼, 권한 허용 버튼 등)
     */
    private fun isDecisionObjectArea(x: Float, y: Float): Boolean {
        // Accessibility Service에서 버튼 위치 정보 가져오기
        val decisionObjects = DecisionObjectDetector.getCurrentDecisionObjects()
        
        return decisionObjects.any { obj ->
            obj.bounds.contains(x.toInt(), y.toInt())
        }
    }
    
    /**
     * 전체 화면 경고 표시
     */
    private fun showInterlockWarning(riskScore: RiskScore) {
        val intent = Intent(context, InterlockActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            putExtra("riskScore", riskScore.value)
            putExtra("pattern", riskScore.pattern.name)
        }
        context.startActivity(intent)
    }
    
    /**
     * 권한 복구 (S3 → S4 → S0)
     */
    fun recoverAuthority(condition: RecoveryCondition) {
        if (currentState != InterlockState.S3_INTERLOCK) {
            return
        }
        
        // S4: 권한 복구 대기 상태로 전이
        currentState = stateTransitionManager.transitionTo(
            from = currentState,
            to = InterlockState.S4_RECOVERY_PENDING,
            reason = "Recovery condition met: ${condition.type}"
        )
        
        // 복구 조건 검증
        if (validateRecoveryCondition(condition)) {
            // S0: 정상 상태로 복귀
            currentState = InterlockState.S0_NORMAL
            
            // Cross-Session Lock 해제
            crossSessionLockStore.clearLockState()
            
            // UI 인터락 해제
            removeUIInterlock()
        }
    }
    
    /**
     * 인터락 재적용 (재부팅 후 복원)
     */
    private fun reapplyInterlock() {
        // 저장된 인터락 상태를 다시 활성화
        applyUIInterlock()
        
        // 사용자에게 보호 상태 알림
        showRestoreNotification()
    }
}

/**
 * Cross-Session Lock 저장소
 * (앱 재시작/재부팅 후에도 인터락 상태 유지)
 */
class CrossSessionLockStore(context: Context) {
    private val prefs = context.getSharedPreferences("interlock_state", Context.MODE_PRIVATE)
    
    fun saveLockState(state: InterlockState) {
        prefs.edit()
            .putString("current_state", state.name)
            .putLong("locked_at", System.currentTimeMillis())
            .apply()
    }
    
    fun restoreLockState(): InterlockState? {
        val stateName = prefs.getString("current_state", null) ?: return null
        val lockedAt = prefs.getLong("locked_at", 0)
        
        // 24시간 이상 경과 시 자동 해제
        val elapsed = System.currentTimeMillis() - lockedAt
        if (elapsed > 24 * 60 * 60 * 1000) {
            clearLockState()
            return null
        }
        
        return InterlockState.valueOf(stateName)
    }
    
    fun clearLockState() {
        prefs.edit().clear().apply()
    }
}
```

---

### 5. 상태 머신 (State Machine) - 청구항 4 구현

```kotlin
/**
 * 인터락 상태 정의 (특허 도면 3)
 */
sealed class InterlockState {
    /**
     * S0: 정상 상태
     * - 위험 신호 없음
     * - 정상적인 사용 가능
     */
    object S0_NORMAL : InterlockState()
    
    /**
     * S1: 감시 상태
     * - 위험도 20-50
     * - 이벤트 모니터링 강화
     */
    object S1_MONITORING : InterlockState()
    
    /**
     * S2: 의심 상태
     * - 위험도 50-80
     * - 경고 표시
     */
    object S2_SUSPICIOUS : InterlockState()
    
    /**
     * S3: 의사결정 인터락 상태
     * - 위험도 80-100
     * - 결정 행위 물리적 차단
     * - Cross-Session Lock 활성화
     */
    object S3_INTERLOCK : InterlockState()
    
    /**
     * S4: 권한 복구 대기 상태
     * - 복구 조건 검증 중
     */
    object S4_RECOVERY_PENDING : InterlockState()
}

/**
 * 상태 전이 관리자
 */
class StateTransitionManager {
    
    // 상태 전이 히스토리
    private val transitionHistory = mutableListOf<StateTransition>()
    
    /**
     * 상태 전이 실행
     */
    fun transitionTo(
        from: InterlockState,
        to: InterlockState,
        reason: String
    ): InterlockState {
        // 유효한 전이인지 검증
        if (!isValidTransition(from, to)) {
            Log.w(TAG, "Invalid state transition: $from -> $to")
            return from
        }
        
        // 전이 기록
        val transition = StateTransition(
            from = from,
            to = to,
            reason = reason,
            timestamp = System.currentTimeMillis()
        )
        transitionHistory.add(transition)
        
        Log.i(TAG, "State transition: $from -> $to (reason: $reason)")
        
        return to
    }
    
    /**
     * 유효한 상태 전이 검증
     */
    private fun isValidTransition(from: InterlockState, to: InterlockState): Boolean {
        return when (from) {
            InterlockState.S0_NORMAL -> {
                to in listOf(
                    InterlockState.S1_MONITORING,
                    InterlockState.S2_SUSPICIOUS,
                    InterlockState.S3_INTERLOCK
                )
            }
            InterlockState.S1_MONITORING -> {
                to in listOf(
                    InterlockState.S0_NORMAL,
                    InterlockState.S2_SUSPICIOUS,
                    InterlockState.S3_INTERLOCK
                )
            }
            InterlockState.S2_SUSPICIOUS -> {
                to in listOf(
                    InterlockState.S0_NORMAL,
                    InterlockState.S1_MONITORING,
                    InterlockState.S3_INTERLOCK
                )
            }
            InterlockState.S3_INTERLOCK -> {
                // S3에서는 오직 S4로만 전이 가능
                to == InterlockState.S4_RECOVERY_PENDING
            }
            InterlockState.S4_RECOVERY_PENDING -> {
                // S4에서는 S0 또는 S3로 전이
                to in listOf(
                    InterlockState.S0_NORMAL,
                    InterlockState.S3_INTERLOCK
                )
            }
        }
    }
    
    companion object {
        private const val TAG = "StateTransitionManager"
    }
}
```

---

### 6. 결정 객체 제어 (400) - 청구항 6, 7 구현

```kotlin
/**
 * 400: 결정 객체 제어 계층
 * 
 * 청구항 6:
 * 금융 관련 결정 객체(410) 또는 시스템 권한 관련 결정 객체(420)
 */
sealed class DecisionObject {
    abstract val id: String
    abstract val bounds: Rect
    abstract val packageName: String
    
    /**
     * 410: 금융 관련 결정 객체
     */
    sealed class Financial : DecisionObject() {
        data class TransferButton(
            override val id: String,
            override val bounds: Rect,
            override val packageName: String,
            val amount: Long? = null
        ) : Financial()
        
        data class OTPInput(
            override val id: String,
            override val bounds: Rect,
            override val packageName: String
        ) : Financial()
        
        data class PasswordInput(
            override val id: String,
            override val bounds: Rect,
            override val packageName: String
        ) : Financial()
    }
    
    /**
     * 420: 시스템 권한 관련 결정 객체
     */
    sealed class SystemPermission : DecisionObject() {
        data class AccessibilityPermission(
            override val id: String,
            override val bounds: Rect,
            override val packageName: String
        ) : SystemPermission()
        
        data class DeviceAdminPermission(
            override val id: String,
            override val bounds: Rect,
            override val packageName: String
        ) : SystemPermission()
        
        data class OverlayPermission(
            override val id: String,
            override val bounds: Rect,
            override val packageName: String
        ) : SystemPermission()
    }
}

/**
 * 430: 결정 실행 차단부
 * 
 * 청구항 7:
 * 결정 객체에 대응하는 실행 명령을 논리적으로 무효화
 */
class DecisionExecutionBlocker {
    
    // 차단된 결정 객체 목록
    private val blockedObjects = mutableSetOf<String>()
    
    /**
     * 결정 객체 차단
     */
    fun blockDecisionObject(obj: DecisionObject) {
        blockedObjects.add(obj.id)
        
        // AccessibilityService를 통해 버튼 비활성화
        disableButton(obj)
        
        // UI 오버레이로 터치 차단
        blockTouchEvents(obj.bounds)
        
        Log.i(TAG, "Decision object blocked: ${obj.id}")
    }
    
    /**
     * 버튼 비활성화
     */
    private fun disableButton(obj: DecisionObject) {
        // AccessibilityNodeInfo를 통해 버튼 찾기
        val nodeInfo = findNodeByBounds(obj.bounds)
        
        nodeInfo?.let { node ->
            // 클릭 불가능 상태로 변경
            node.isClickable = false
            node.isEnabled = false
            
            // 시각적 피드백 (회색 처리)
            node.performAction(AccessibilityNodeInfo.ACTION_CLEAR_FOCUS)
        }
    }
    
    /**
     * 터치 이벤트 차단
     */
    private fun blockTouchEvents(bounds: Rect) {
        // 해당 영역에 투명 오버레이 생성
        val overlay = createBlockingOverlay(bounds)
        
        overlay.setOnTouchListener { _, event ->
            // 모든 터치 이벤트 소비
            if (event.action == MotionEvent.ACTION_DOWN) {
                // 차단 메시지 표시
                showBlockedToast()
                return@setOnTouchListener true
            }
            false
        }
    }
    
    /**
     * 차단 해제
     */
    fun unblockDecisionObject(objId: String) {
        blockedObjects.remove(objId)
        // 버튼 재활성화 및 오버레이 제거
        // ...
    }
    
    /**
     * 결정 객체가 차단 상태인지 확인
     */
    fun isBlocked(objId: String): Boolean {
        return objId in blockedObjects
    }
    
    private fun showBlockedToast() {
        // "보안상 이 작업은 제한되었습니다" 토스트 표시
    }
    
    companion object {
        private const val TAG = "DecisionExecutionBlocker"
    }
}
```

---

### 7. 권한 복구 계층 (500) - 청구항 8, 9, 10 구현

```kotlin
/**
 * 140: 권한 제한 처리부
 * (500: 권한 복구 계층 통합)
 */
class AuthorityRecoveryLayer {
    
    // 510: 시간 경과 기반 복구부
    private val timeBasedRecovery = TimeBasedRecovery()
    
    // 520: 외부 승인 기반 복구부
    private val externalApprovalRecovery = ExternalApprovalRecovery()
    
    // 600: 사용자 재인증 계층
    private val userReauthentication = UserReauthentication()
    
    /**
     * 복구 조건 검증
     */
    suspend fun checkRecoveryCondition(): RecoveryCondition? {
        // 청구항 8: 시간 경과
        timeBasedRecovery.check()?.let { return it }
        
        // 청구항 9: 외부 승인
        externalApprovalRecovery.check()?.let { return it }
        
        // 청구항 10: 사용자 재인증
        userReauthentication.check()?.let { return it }
        
        return null
    }
}

/**
 * 510: 시간 경과 기반 복구부
 * 
 * 청구항 8:
 * 기설정된 시간이 경과한 경우 제한 해제
 */
class TimeBasedRecovery {
    
    private var interlockStartTime: Long = 0
    private val cooldownDuration = 30 * 60 * 1000L // 30분
    
    fun startCooldown() {
        interlockStartTime = System.currentTimeMillis()
    }
    
    fun check(): RecoveryCondition? {
        if (interlockStartTime == 0L) return null
        
        val elapsed = System.currentTimeMillis() - interlockStartTime
        
        return if (elapsed >= cooldownDuration) {
            RecoveryCondition.TimeBased(
                elapsed = elapsed,
                required = cooldownDuration
            )
        } else {
            null
        }
    }
    
    fun getRemainingTime(): Long {
        val elapsed = System.currentTimeMillis() - interlockStartTime
        return (cooldownDuration - elapsed).coerceAtLeast(0)
    }
}

/**
 * 520: 외부 승인 기반 복구부
 * 
 * 청구항 9:
 * 신뢰된 외부 단말로부터 승인 신호가 수신된 경우에만 제한 해제
 */
class ExternalApprovalRecovery {
    
    // 신뢰된 외부 단말 목록 (가족/보호자)
    private val trustedDevices = mutableSetOf<String>()
    
    /**
     * 외부 승인 요청 전송
     */
    suspend fun requestApproval(userId: String): Boolean {
        // Firebase Cloud Messaging을 통해 보호자 단말에 승인 요청
        val message = ApprovalRequest(
            userId = userId,
            reason = "보이스피싱 의심 상황 감지",
            timestamp = System.currentTimeMillis()
        )
        
        return sendFCMMessage(message)
    }
    
    /**
     * 외부 승인 수신 확인
     */
    fun check(): RecoveryCondition? {
        // FCM을 통해 수신된 승인 메시지 확인
        val approval = checkPendingApproval()
        
        return approval?.let {
            RecoveryCondition.ExternalApproval(
                approverDeviceId = it.deviceId,
                approverName = it.name,
                timestamp = it.timestamp
            )
        }
    }
    
    /**
     * 신뢰된 기기 등록
     */
    fun registerTrustedDevice(deviceId: String, deviceName: String) {
        trustedDevices.add(deviceId)
        // 서버에 등록
        // ...
    }
}

/**
 * 600: 사용자 재인증 계층
 * 
 * 청구항 10:
 * 사용자 재인증이 완료된 경우에만 제한 해제
 */
class UserReauthentication {
    
    // 610: 사용자 확인 입력부
    private val userInputCapture = UserInputCapture()
    
    // 620: 재인증 판단부
    private val authenticationValidator = AuthenticationValidator()
    
    /**
     * 재인증 프로세스 시작
     */
    suspend fun startReauthentication(): Boolean {
        // 1. 사용자 확인 입력 받기
        val userInput = userInputCapture.captureInput()
        
        // 2. 재인증 판단
        val isValid = authenticationValidator.validate(userInput)
        
        return isValid
    }
    
    fun check(): RecoveryCondition? {
        // 재인증 완료 여부 확인
        return if (authenticationValidator.isReauthenticated()) {
            RecoveryCondition.UserReauthentication(
                method = "PIN/Biometric",
                timestamp = System.currentTimeMillis()
            )
        } else {
            null
        }
    }
}

/**
 * 복구 조건 타입
 */
sealed class RecoveryCondition {
    abstract val timestamp: Long
    
    data class TimeBased(
        val elapsed: Long,
        val required: Long,
        override val timestamp: Long = System.currentTimeMillis()
    ) : RecoveryCondition()
    
    data class ExternalApproval(
        val approverDeviceId: String,
        val approverName: String,
        override val timestamp: Long
    ) : RecoveryCondition()
    
    data class UserReauthentication(
        val method: String,
        override val timestamp: Long
    ) : RecoveryCondition()
}
```

---

## 🧠 온디바이스 AI 엔진 (특허 보완)

### Selective Trigger 구현

```kotlin
/**
 * 온디바이스 AI 엔진
 * - TensorFlow Lite 기반
 * - Selective Trigger 적용 (배터리 최적화)
 */
class OnDeviceAIEngine(private val context: Context) {
    
    // TFLite 인터프리터
    private var interpreter: Interpreter? = null
    
    // MediaPipe 파이프라인
    private val mediaPipe = MediaPipeProcessor(context)
    
    // Whisper STT 엔진
    private val whisperSTT = WhisperSTTEngine(context)
    
    // AI 활성화 상태
    private var isAIActive = false
    
    /**
     * Selective Trigger: 규칙 점수가 임계치 초과 시에만 AI 활성화
     */
    fun maybeActivateAI(ruleScore: Int) {
        if (ruleScore >= 40 && !isAIActive) {
            activateAI()
        } else if (ruleScore < 20 && isAIActive) {
            deactivateAI()
        }
    }
    
    /**
     * AI 활성화
     */
    private fun activateAI() {
        isAIActive = true
        loadModel()
        Log.i(TAG, "AI engine activated")
    }
    
    /**
     * AI 비활성화
     */
    private fun deactivateAI() {
        isAIActive = false
        unloadModel()
        Log.i(TAG, "AI engine deactivated")
    }
    
    /**
     * 모델 로드
     */
    private fun loadModel() {
        val modelFile = loadModelFile("phishing_detection_model.tflite")
        interpreter = Interpreter(modelFile)
    }
    
    /**
     * AI 기반 위험도 점수 산출
     */
    fun score(event: IntegratedEvent): Float {
        if (!isAIActive) return 0f
        
        try {
            // 입력 데이터 준비
            val inputData = prepareInputData(event)
            
            // 추론 실행
            val outputData = FloatArray(1)
            interpreter?.run(inputData, outputData)
            
            // 점수 반환 (0.0 ~ 1.0)
            return outputData[0] * 100
        } catch (e: Exception) {
            Log.e(TAG, "AI inference error", e)
            return 0f
        }
    }
    
    /**
     * 입력 데이터 준비
     */
    private fun prepareInputData(event: IntegratedEvent): Array<FloatArray> {
        // 특징 벡터 생성
        val features = FloatArray(50) // 예시: 50개 특징
        
        // 1. 이벤트 패턴
        features[0] = when (event.pattern) {
            EventPattern.CALL_BANKING_COMBINATION -> 1.0f
            EventPattern.CALL_REMOTE_COMBINATION -> 0.9f
            EventPattern.CALL_PERMISSION_COMBINATION -> 0.8f
            else -> 0.0f
        }
        
        // 2. 시간 특징
        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        features[1] = hour / 24.0f
        
        // 3. 이벤트 시퀀스 특징
        features[2] = event.eventSequence.size / 10.0f
        
        // ... 더 많은 특징
        
        return arrayOf(features)
    }
    
    companion object {
        private const val TAG = "OnDeviceAIEngine"
    }
}
```

---

## 📊 증거 보관함 (Evidence Vault)

### Decision Blackbox 구현

```kotlin
/**
 * 증거 보관함 시스템
 * - Decision Blackbox 개념
 * - 선별 기록 원칙
 */
class EvidenceVault(private val context: Context) {
    
    private val database = EvidenceDatabase.getInstance(context)
    private val whisperSTT = WhisperSTTEngine(context)
    
    // 녹음 활성화 여부
    private var isRecordingActive = false
    
    /**
     * 위험 임계치 초과 시 선별 기록 시작
     */
    fun startSelectiveRecording(riskScore: RiskScore) {
        if (riskScore.value < 60) return // 임계치 이하는 기록 안 함
        
        if (!isRecordingActive) {
            isRecordingActive = true
            
            // 사용자 동의 확인
            if (!hasUserConsent()) {
                requestRecordingConsent()
                return
            }
            
            startRecording()
        }
    }
    
    /**
     * 녹음 시작
     */
    private fun startRecording() {
        // MediaRecorder 초기화
        // ...
        
        Log.i(TAG, "Evidence recording started")
    }
    
    /**
     * 증거 패키지 생성
     */
    suspend fun createEvidencePackage(interlockLog: InterlockLog): EvidencePackage {
        val timeline = TimelineBuilder.build(interlockLog)
        
        // STT 요약
        val audioFile = interlockLog.audioRecordingPath
        val transcript = if (audioFile != null) {
            whisperSTT.transcribe(audioFile)
        } else {
            null
        }
        
        // 핵심 멘트 추출
        val keyPhrases = extractKeyPhrases(transcript)
        
        return EvidencePackage(
            id = UUID.randomUUID().toString(),
            timeline = timeline,
            transcript = transcript,
            keyPhrases = keyPhrases,
            riskScore = interlockLog.riskScore,
            userActions = interlockLog.userActions,
            createdAt = System.currentTimeMillis()
        )
    }
    
    /**
     * 핵심 멘트 추출
     */
    private fun extractKeyPhrases(transcript: String?): List<String> {
        if (transcript == null) return emptyList()
        
        val dangerousKeywords = listOf(
            "지금 당장", "검찰청", "금융감독원", "압류", "체포",
            "안전계좌", "보안점검", "원격지원", "계좌번호", "송금"
        )
        
        return dangerousKeywords.filter { keyword ->
            transcript.contains(keyword, ignoreCase = true)
        }
    }
    
    companion object {
        private const val TAG = "EvidenceVault"
    }
}

/**
 * 증거 패키지 데이터 모델
 */
data class EvidencePackage(
    val id: String,
    val timeline: Timeline,
    val transcript: String?,
    val keyPhrases: List<String>,
    val riskScore: RiskScore,
    val userActions: List<UserAction>,
    val createdAt: Long
) {
    /**
     * 법적 신고용 PDF 생성
     */
    fun exportToPDF(): File {
        // PDF 문서 생성
        // ...
        return File("")
    }
}
```

---

## 🔒 이중 잠금 플랫폼 (Double Lock Platform)

### Closed-Loop System 구현

```kotlin
/**
 * 이중 잠금 플랫폼
 * - 단말 Lock + 서버 Lock
 * - Closed-Loop System (양방향 동기화)
 */
class DoubleLockPlatform(
    private val context: Context,
    private val serverAPI: ServerLockAPI
) {
    
    /**
     * 이중 잠금 활성화
     */
    suspend fun activateDoubleLock(userId: String, reason: String) {
        // 1차: 단말 잠금
        val deviceLock = DeviceLock.activate(context)
        
        // 2차: 서버 잠금 (금융기관 연동)
        val serverLock = serverAPI.activateLock(
            userId = userId,
            reason = reason,
            timestamp = System.currentTimeMillis()
        )
        
        // 양방향 동기화
        if (deviceLock.isActive && serverLock.isActive) {
            Log.i(TAG, "Double lock activated successfully")
        } else {
            // 한쪽 실패 시 재시도
            retryDoubleLock(userId, reason)
        }
    }
    
    /**
     * 이중 잠금 해제
     */
    suspend fun deactivateDoubleLock(userId: String, recoveryCondition: RecoveryCondition) {
        // 복구 조건 검증
        val isValid = validateRecoveryCondition(recoveryCondition)
        
        if (!isValid) {
            throw IllegalStateException("Invalid recovery condition")
        }
        
        // 1차: 서버 잠금 해제 (먼저 서버에서 승인)
        serverAPI.deactivateLock(userId, recoveryCondition)
        
        // 2차: 단말 잠금 해제
        DeviceLock.deactivate(context)
        
        Log.i(TAG, "Double lock deactivated")
    }
    
    /**
     * 동기화 상태 확인
     */
    suspend fun checkSyncStatus(userId: String): SyncStatus {
        val deviceStatus = DeviceLock.getStatus()
        val serverStatus = serverAPI.getLockStatus(userId)
        
        return when {
            deviceStatus.isLocked && serverStatus.isLocked -> SyncStatus.SYNCED
            !deviceStatus.isLocked && !serverStatus.isLocked -> SyncStatus.SYNCED
            else -> SyncStatus.OUT_OF_SYNC
        }
    }
    
    companion object {
        private const val TAG = "DoubleLockPlatform"
    }
}

/**
 * 서버 잠금 API 인터페이스
 */
interface ServerLockAPI {
    suspend fun activateLock(userId: String, reason: String, timestamp: Long): ServerLockResult
    suspend fun deactivateLock(userId: String, condition: RecoveryCondition)
    suspend fun getLockStatus(userId: String): ServerLockStatus
}
```

---

## 📈 성능 최적화

### 배터리 효율 전략

```kotlin
/**
 * 배터리 최적화 전략
 * - Selective Trigger로 AI 최소 활성화
 * - 이벤트 기반 모니터링 (폴링 최소화)
 */
object BatteryOptimization {
    
    /**
     * Doze Mode 화이트리스트 요청
     */
    fun requestBatteryOptimizationExemption(activity: Activity) {
        val intent = Intent().apply {
            action = Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS
            data = Uri.parse("package:${activity.packageName}")
        }
        activity.startActivity(intent)
    }
    
    /**
     * WorkManager 활용 백그라운드 작업
     */
    fun schedulePeriodicCheck(context: Context) {
        val workRequest = PeriodicWorkRequestBuilder<InterlockCheckWorker>(
            15, TimeUnit.MINUTES // 최소 간격
        ).build()
        
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            "interlock_check",
            ExistingPeriodicWorkPolicy.KEEP,
            workRequest
        )
    }
}
```

---

## 🚀 배포 전략 (이중 트랙)

### 트랙 A: Google Play Store (대중용)

```kotlin
/**
 * 접근성 서비스 기반 구현
 * - 권한: Accessibility Service
 * - 타깃: 일반 사용자
 */
class SedsAccessibilityService : AccessibilityService() {
    
    override fun onServiceConnected() {
        // 접근성 서비스 활성화
        val info = AccessibilityServiceInfo().apply {
            eventTypes = AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED or
                        AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED
            feedbackType = AccessibilityServiceInfo.FEEDBACK_GENERIC
            flags = AccessibilityServiceInfo.FLAG_REPORT_VIEW_IDS or
                   AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS
            notificationTimeout = 100
        }
        serviceInfo = info
    }
    
    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // 이벤트 감지 및 처리
        // ...
    }
    
    override fun onInterrupt() {
        // 서비스 중단 처리
    }
}
```

### 트랙 B: MDM/Enterprise (기관용)

```kotlin
/**
 * Device Owner 기반 구현
 * - 권한: BIND_DEVICE_ADMIN
 * - 타깃: 금융기관, 통신사
 */
class SedsDeviceAdminReceiver : DeviceAdminReceiver() {
    
    override fun onEnabled(context: Context, intent: Intent) {
        // Device Admin 활성화
        val dpm = context.getSystemService(Context.DEVICE_POLICY_SERVICE) 
            as DevicePolicyManager
        
        val componentName = ComponentName(context, SedsDeviceAdminReceiver::class.java)
        
        // 강력한 권한으로 인터락 적용
        dpm.setApplicationRestrictions(
            componentName,
            "com.banking.app",
            restrictionBundle
        )
    }
}
```

---

## 📝 변경 이력

### v2.0 (2026-02-07) - 특허 기술 통합
- ✅ 특허 명세서 기반 모듈 구조 재설계
- ✅ 의사결정 인터락 플랫폼 (100) 상세 설계
- ✅ 5단계 상태 머신 (S0~S4) 구현
- ✅ Cross-Session Lock 메커니즘 추가
- ✅ UI 레이어 입력 가로채기 구현
- ✅ 이중 잠금 플랫폼 설계
- ✅ 온디바이스 AI + Selective Trigger
- ✅ 증거 보관함 (Decision Blackbox)
- ✅ 이중 트랙 배포 전략

### v0.1 (2026-02-07) - 초기 버전
- ✅ 기본 접근성 서비스 구현
- ✅ MainActivity 및 UI 테마 설정

---

**문서 작성**: Claude (Anthropic)  
**검토**: 형님 (Lingora)  
**특허 출원**: 의사결정 인터락 (Decision Interlock)  
**최종 수정일**: 2026-02-07
