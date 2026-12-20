package com.limelight.binding.audio

internal enum class WriteResult { OK, PAUSED, INVALID, FAILED, DEAD }

/** Decoder-thread policy. Never interpret an unexpected compressed frame as PCM. */
internal class AudioRecovery {
    enum class Action { NONE, REBUILD, FALLBACK }
    private var failures = 0
    private var rebuilt = false
    private var invalid = 0

    fun record(result: WriteResult): Action {
        when (result) {
            WriteResult.OK -> {
                failures = 0
                invalid = 0
                rebuilt = false
            }
            WriteResult.PAUSED -> return Action.NONE
            WriteResult.INVALID -> if (++invalid >= 4) return Action.FALLBACK
            WriteResult.DEAD, WriteResult.FAILED -> {
                if (result == WriteResult.DEAD || ++failures >= 3) {
                    if (rebuilt) return Action.FALLBACK
                    rebuilt = true
                    failures = 0
                    return Action.REBUILD
                }
            }
        }
        return Action.NONE
    }
}
