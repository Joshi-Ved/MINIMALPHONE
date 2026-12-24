package com.example.minimalphone.domain.model

/** Whether the ticked apps are the distracting ones, or the only ones that are not. */
enum class AppBlockMode {
    BLOCK_SELECTED,
    ALLOW_ONLY_WHITELIST,
}
