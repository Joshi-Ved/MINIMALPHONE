package com.example.minimalphone.domain.model

/** The rule that blocked an app. [DecideBlockUseCase] documents which one wins. */
enum class BlockKind { APP_LIMIT, FOCUS_SESSION, SCHEDULE, DAILY_LIMIT, BLOCK_LIST, PAUSE, REMOVAL }

/**
 * Why an app may not be opened right now, or for [BlockKind.REMOVAL], not be removed. [scheduleName] is only
 * set for [BlockKind.SCHEDULE].
 */
data class BlockReason(
    val kind: BlockKind,
    val scheduleName: String = "",
)
