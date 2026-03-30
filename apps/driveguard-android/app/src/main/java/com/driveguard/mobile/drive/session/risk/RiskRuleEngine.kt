package com.driveguard.mobile.drive.session.risk

import com.driveguard.mobile.inference.face.FaceSignalSnapshot
import java.util.UUID
import kotlin.math.abs

enum class RiskEventType(
    val wireName: String,
    val displayTitle: String,
) {
    DROWSINESS_SUSPECTED(
        wireName = "drowsiness_suspected",
        displayTitle = "Drowsiness suspected",
    ),
    DISTRACTION_SUSPECTED(
        wireName = "distraction_suspected",
        displayTitle = "Distraction suspected",
    ),
    FACE_MISSING(
        wireName = "face_missing",
        displayTitle = "Face missing",
    ),
}

data class RiskAlertState(
    val type: RiskEventType,
    val title: String,
    val detail: String,
    val severityLabel: String,
    val activeSinceEpochMs: Long,
)

data class RiskEventTrigger(
    val id: String,
    val type: RiskEventType,
    val title: String,
    val detail: String,
    val severityLabel: String,
    val triggeredAtEpochMs: Long,
)

data class RiskRuleEvaluation(
    val activeAlerts: List<RiskAlertState>,
    val newEvents: List<RiskEventTrigger>,
)

class RiskRuleEngine {
    private val drowsinessTracker = RuleTracker()
    private val distractionTracker = RuleTracker()
    private val faceMissingTracker = RuleTracker()

    fun evaluate(
        snapshot: FaceSignalSnapshot,
        nowEpochMs: Long = System.currentTimeMillis(),
    ): RiskRuleEvaluation {
        val activeAlerts = mutableListOf<RiskAlertState>()
        val newEvents = mutableListOf<RiskEventTrigger>()

        val faceMissingOutcome = evaluateRule(
            tracker = faceMissingTracker,
            nowEpochMs = nowEpochMs,
            conditionMet = !snapshot.facePresent,
            minDurationMs = FACE_MISSING_MIN_DURATION_MS,
            cooldownMs = FACE_MISSING_COOLDOWN_MS,
            type = RiskEventType.FACE_MISSING,
            severityLabel = "high",
            detail = {
                "Driver face has been missing from the frame for at least 2 seconds."
            },
        )
        faceMissingOutcome.activeAlert?.let(activeAlerts::add)
        faceMissingOutcome.newEvent?.let(newEvents::add)

        val drowsinessCondition = snapshot.facePresent &&
            (
                snapshot.eyeClosurePercent >= DROWSINESS_EYE_CLOSURE_THRESHOLD ||
                    snapshot.yawnPercent >= DROWSINESS_YAWN_THRESHOLD
                )
        val drowsinessDetail = when {
            snapshot.eyeClosurePercent >= DROWSINESS_EYE_CLOSURE_THRESHOLD &&
                snapshot.yawnPercent >= DROWSINESS_YAWN_THRESHOLD ->
                "Eyes look heavily closed and mouth opening is elevated."

            snapshot.eyeClosurePercent >= DROWSINESS_EYE_CLOSURE_THRESHOLD ->
                "Eye closure stayed above the local drowsiness threshold."

            else ->
                "Mouth opening stayed above the local drowsiness threshold."
        }
        val drowsinessOutcome = evaluateRule(
            tracker = drowsinessTracker,
            nowEpochMs = nowEpochMs,
            conditionMet = drowsinessCondition,
            minDurationMs = DROWSINESS_MIN_DURATION_MS,
            cooldownMs = DROWSINESS_COOLDOWN_MS,
            type = RiskEventType.DROWSINESS_SUSPECTED,
            severityLabel = "medium",
            detail = { drowsinessDetail },
        )
        drowsinessOutcome.activeAlert?.let(activeAlerts::add)
        drowsinessOutcome.newEvent?.let(newEvents::add)

        val distractionCondition = snapshot.facePresent &&
            abs(snapshot.headTurnPercent) >= DISTRACTION_HEAD_TURN_THRESHOLD
        val distractionDirection = when {
            snapshot.headTurnPercent >= DISTRACTION_HEAD_TURN_THRESHOLD -> "right"
            snapshot.headTurnPercent <= -DISTRACTION_HEAD_TURN_THRESHOLD -> "left"
            else -> "away"
        }
        val distractionOutcome = evaluateRule(
            tracker = distractionTracker,
            nowEpochMs = nowEpochMs,
            conditionMet = distractionCondition,
            minDurationMs = DISTRACTION_MIN_DURATION_MS,
            cooldownMs = DISTRACTION_COOLDOWN_MS,
            type = RiskEventType.DISTRACTION_SUSPECTED,
            severityLabel = "medium",
            detail = {
                "Head orientation stayed turned to the $distractionDirection beyond the local distraction threshold."
            },
        )
        distractionOutcome.activeAlert?.let(activeAlerts::add)
        distractionOutcome.newEvent?.let(newEvents::add)

        return RiskRuleEvaluation(
            activeAlerts = activeAlerts,
            newEvents = newEvents,
        )
    }

    fun reset() {
        drowsinessTracker.reset()
        distractionTracker.reset()
        faceMissingTracker.reset()
    }

    private fun evaluateRule(
        tracker: RuleTracker,
        nowEpochMs: Long,
        conditionMet: Boolean,
        minDurationMs: Long,
        cooldownMs: Long,
        type: RiskEventType,
        severityLabel: String,
        detail: () -> String,
    ): RuleOutcome {
        if (!conditionMet) {
            tracker.conditionSinceEpochMs = null
            tracker.activeSinceEpochMs = null
            return RuleOutcome()
        }

        val conditionSince = tracker.conditionSinceEpochMs ?: nowEpochMs.also {
            tracker.conditionSinceEpochMs = it
        }
        val activeSince = tracker.activeSinceEpochMs
        val newEvent = if (
            activeSince == null &&
            nowEpochMs - conditionSince >= minDurationMs &&
            nowEpochMs - tracker.lastTriggeredAtEpochMs >= cooldownMs
        ) {
            tracker.activeSinceEpochMs = conditionSince
            tracker.lastTriggeredAtEpochMs = nowEpochMs
            RiskEventTrigger(
                id = UUID.randomUUID().toString(),
                type = type,
                title = type.displayTitle,
                detail = detail(),
                severityLabel = severityLabel,
                triggeredAtEpochMs = nowEpochMs,
            )
        } else {
            null
        }

        val effectiveActiveSince = tracker.activeSinceEpochMs
        val activeAlert = if (effectiveActiveSince != null) {
            RiskAlertState(
                type = type,
                title = type.displayTitle,
                detail = detail(),
                severityLabel = severityLabel,
                activeSinceEpochMs = effectiveActiveSince,
            )
        } else {
            null
        }

        return RuleOutcome(
            activeAlert = activeAlert,
            newEvent = newEvent,
        )
    }

    private data class RuleTracker(
        var conditionSinceEpochMs: Long? = null,
        var activeSinceEpochMs: Long? = null,
        var lastTriggeredAtEpochMs: Long = 0L,
    ) {
        fun reset() {
            conditionSinceEpochMs = null
            activeSinceEpochMs = null
            lastTriggeredAtEpochMs = 0L
        }
    }

    private data class RuleOutcome(
        val activeAlert: RiskAlertState? = null,
        val newEvent: RiskEventTrigger? = null,
    )

    companion object {
        private const val DROWSINESS_EYE_CLOSURE_THRESHOLD = 72
        private const val DROWSINESS_YAWN_THRESHOLD = 68
        private const val DISTRACTION_HEAD_TURN_THRESHOLD = 28

        private const val DROWSINESS_MIN_DURATION_MS = 2_000L
        private const val DISTRACTION_MIN_DURATION_MS = 1_500L
        private const val FACE_MISSING_MIN_DURATION_MS = 2_000L

        private const val DROWSINESS_COOLDOWN_MS = 9_000L
        private const val DISTRACTION_COOLDOWN_MS = 7_000L
        private const val FACE_MISSING_COOLDOWN_MS = 8_000L
    }
}
