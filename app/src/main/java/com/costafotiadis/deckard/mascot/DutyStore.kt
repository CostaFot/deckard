package com.costafotiadis.deckard.mascot

import com.costafotiadis.logging.logDebug
import java.io.File
import java.io.IOException

/**
 * Whether Deckard is meant to be out: somebody has called him out and not stopped him since.
 *
 * Android has him back by itself after a crash, but forgets about him when the phone restarts or the app is
 * updated, and then this is all there is to go by. It is an empty file in [folder], which is there while he is on
 * duty. In the app that is a folder Android leaves out of backups, since on another phone nobody has called him yet.
 */
class DutyStore(folder: File) {
    private val mark = File(folder, "on_duty")

    var isOnDuty: Boolean
        get() = mark.exists()
        set(value) {
            try {
                if (value) mark.createNewFile() else mark.delete()
            } catch (failure: IOException) {
                logDebug { "could not note down that he is on duty: $failure" }
            }
        }
}
