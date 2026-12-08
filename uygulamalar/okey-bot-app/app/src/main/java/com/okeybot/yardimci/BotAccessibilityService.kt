package com.okeybot.yardimci

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.Intent
import android.graphics.Path
import android.view.accessibility.AccessibilityEvent
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/** Yalnızca ekrana dokunmak için kullanılır; ekrandaki içeriği okumaz. */
class BotAccessibilityService : AccessibilityService() {
    companion object {
        @Volatile
        var instance: BotAccessibilityService? = null
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
    }

    override fun onUnbind(intent: Intent?): Boolean {
        instance = null
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        instance = null
        super.onDestroy()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {}

    override fun onInterrupt() {}

    /** Ekran piksel koordinatına kısa bir dokunuş gönderir. Bitene kadar bekler. */
    fun dokun(x: Float, y: Float): Boolean {
        val yol = Path().apply { moveTo(x, y) }
        val hareket = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(yol, 0, 60))
            .build()
        val kilit = CountDownLatch(1)
        var tamam = false
        val gonderildi = dispatchGesture(hareket, object : GestureResultCallback() {
            override fun onCompleted(gestureDescription: GestureDescription?) {
                tamam = true
                kilit.countDown()
            }

            override fun onCancelled(gestureDescription: GestureDescription?) {
                kilit.countDown()
            }
        }, null)
        if (!gonderildi) return false
        kilit.await(2, TimeUnit.SECONDS)
        return tamam
    }
}
