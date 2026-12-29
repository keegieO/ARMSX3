package com.armsx2.config

import com.armsx2.runtime.MainActivityRuntime

/**
 * Pocket 6 Boost: one switch over four speedups the core has but leaves off by default.
 *
 * The config database turns them on for the few titles they were measured on. This lets a player
 * try them on any game. It is only a shortcut: the values are recorded in [CoreSettingOverrides],
 * the store behind All Core Settings, so each one can still be seen and changed there.
 *
 * All four are read when a game boots, and the core refuses to change them under a running one, so
 * a pick takes effect the next time the game starts.
 */
object Pocket6Boost {
    enum class Mode {
        /** Nothing recorded: a game follows the global choice and its database entry. */
        DEFAULT,

        /** Recorded off. For a single game this also beats its database entry. */
        OFF,
        ON,

        /** Some of the four were set by hand to other values. */
        CUSTOM,
    }

    private class Node(val path: String, val off: String, val on: String)

    /** Paths as in the core's config tree, values as settingsSet takes them. [Node.off] is the
     *  core's own default for each (rpcs3/Emu/system_config.h). */
    private val NODES = listOf(
        Node("Video@@Vulkan@@Vertex Fetch Specialization", off = "false", on = "true"),
        // 1024 is the value measured on a Retroid Pocket 6 (ARMSX3 PR #233).
        Node("Video@@Vulkan@@Early Submit Draw Threshold", off = "0", on = "1024"),
        Node("Video@@Vulkan@@Fence Poll Completion Markers", off = "false", on = "true"),
        // Part of the SPU cache key, so a game compiles its SPU code again after a change.
        Node("Core@@SPU Inline Interrupt Idioms", off = "false", on = "true"),
    )

    /** Every path the switch covers, with the core's default. */
    internal val stock: Map<String, String> = NODES.associate { it.path to it.off }

    /** What [records], the edits kept for one scope, amount to. */
    internal fun modeOf(records: Map<String, String>): Mode = when {
        NODES.none { it.path in records } -> Mode.DEFAULT
        NODES.all { records[it.path] == it.on } -> Mode.ON
        NODES.all { records[it.path] == it.off } -> Mode.OFF
        else -> Mode.CUSTOM
    }

    /** [records] with the four set to [mode], and every other edit left as it was. */
    internal fun edited(records: Map<String, String>, mode: Mode): Map<String, String> {
        val others = records.filterKeys { it !in stock }
        return when (mode) {
            Mode.DEFAULT -> others
            Mode.OFF -> others + stock
            Mode.ON -> others + NODES.associate { it.path to it.on }
            Mode.CUSTOM -> records
        }
    }

    fun mode(scope: SettingsScope, serial: String?): Mode =
        modeOf(CoreSettingOverrides.load(scope, serial))

    fun set(scope: SettingsScope, serial: String?, mode: Mode) {
        if (mode == Mode.CUSTOM) return
        CoreSettingOverrides.replace(scope, serial, edited(CoreSettingOverrides.load(scope, serial), mode))

        // The store only decides what the next push writes. Push now, as All Core Settings does.
        runCatching {
            ConfigStore.resolveForGame(MainActivityRuntime.currentGame.value?.settingsKey).applyTo()
        }
    }
}
