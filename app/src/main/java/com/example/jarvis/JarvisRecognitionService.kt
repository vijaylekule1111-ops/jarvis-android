package com.example.jarvis

import android.content.Intent
import android.os.Bundle
import android.speech.RecognitionService
import android.speech.SpeechRecognizer

/**
 * Android 12+ requires this component to be declared in the voice-interaction
 * metadata. The app's foreground voice-command flow continues to use its
 * existing RecognizerIntent integration.
 */
class JarvisRecognitionService : RecognitionService() {
    override fun onStartListening(intent: Intent?, callback: Callback?) {
        callback?.error(SpeechRecognizer.ERROR_CLIENT)
    }

    override fun onStopListening(callback: Callback?) {
        callback?.error(SpeechRecognizer.ERROR_CLIENT)
    }

    override fun onCancel(callback: Callback?) {
        // No active recognition session to cancel.
    }
}
