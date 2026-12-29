package com.voicecontrol.app

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.provider.Settings
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.widget.Button
import android.widget.Switch
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat

class MainActivity : AppCompatActivity() {

    private lateinit var tvStatus: TextView
    private lateinit var tvTranscript: TextView
    private lateinit var btnListen: Button
    private lateinit var switchContinuous: Switch
    private lateinit var commandRouter: CommandRouter

    private var speechRecognizer: SpeechRecognizer? = null
    private var isListening = false

    private val micPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        updateStatus()
        if (granted) {
            tvTranscript.text = "마이크 권한이 허용됐어요. '말로 명령하기'를 눌러 보세요!"
        } else {
            tvTranscript.text = "마이크 권한이 필요합니다."
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        commandRouter = CommandRouter(this)
        tvStatus = findViewById(R.id.tvStatus)
        tvTranscript = findViewById(R.id.tvTranscript)
        btnListen = findViewById(R.id.btnListen)
        switchContinuous = findViewById(R.id.switchContinuous)

        findViewById<Button>(R.id.btnAccessibility).setOnClickListener {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        }

        findViewById<Button>(R.id.btnMicPermission).setOnClickListener {
            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }

        btnListen.setOnClickListener {
            if (isListening) {
                stopListening()
            } else {
                startListening()
            }
        }

        initRecognizer()
        updateStatus()
    }

    override fun onResume() {
        super.onResume()
        updateStatus()
    }

    override fun onDestroy() {
        super.onDestroy()
        speechRecognizer?.destroy()
        speechRecognizer = null
    }

    private fun updateStatus() {
        val hasMic = ContextCompat.checkSelfPermission(
            this, Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        val hasAccess = VoiceAccessibilityService.instance != null
        val micLabel = if (hasMic) "켜짐 ✅" else "필요 ⚠️"
        val accessLabel = if (hasAccess) "켜짐 ✅" else "꺼짐 ⚠️"
        tvStatus.text = "마이크 권한: $micLabel\n접근성 제어: $accessLabel"
    }

    private fun initRecognizer() {
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            tvTranscript.text = "이 기기에서 음성 인식을 사용할 수 없어요."
            return
        }
        speechRecognizer = SpeechRecognizer.createSpeechRecognizer(this).apply {
            setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {
                    isListening = true
                    btnListen.text = "⏹ 듣는 중... (누르면 중지)"
                    tvTranscript.text = "말씀하세요..."
                }

                override fun onBeginningOfSpeech() {}
                override fun onRmsChanged(rmsdB: Float) {}
                override fun onBufferReceived(buffer: ByteArray?) {}

                override fun onEndOfSpeech() {
                    isListening = false
                    btnListen.text = "🎤 말로 명령하기"
                }

                override fun onError(error: Int) {
                    isListening = false
                    btnListen.text = "🎤 말로 명령하기"
                    tvTranscript.text = "다시 한 번 말씀해 주세요. (오류 코드: $error)"
                    if (switchContinuous.isChecked && error == SpeechRecognizer.ERROR_NO_MATCH) {
                        btnListen.postDelayed({ startListening() }, 700)
                    }
                }

                override fun onResults(results: Bundle?) {
                    isListening = false
                    btnListen.text = "🎤 말로 명령하기"
                    val spoken = results
                        ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        ?.firstOrNull()
                        .orEmpty()
                    if (spoken.isNotBlank()) {
                        val reply = commandRouter.execute(spoken)
                        tvTranscript.text = "들린 말: \"$spoken\"\n결과: $reply"
                    }
                    if (switchContinuous.isChecked) {
                        btnListen.postDelayed({ startListening() }, 900)
                    }
                }

                override fun onPartialResults(partialResults: Bundle?) {
                    val partial = partialResults
                        ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        ?.firstOrNull()
                    if (!partial.isNullOrBlank()) {
                        tvTranscript.text = "듣는 중: $partial"
                    }
                }

                override fun onEvent(eventType: Int, params: Bundle?) {}
            })
        }
    }

    private fun startListening() {
        val hasMic = ContextCompat.checkSelfPermission(
            this, Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (!hasMic) {
            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
            return
        }
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ko-KR")
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
        }
        speechRecognizer?.startListening(intent)
    }

    private fun stopListening() {
        isListening = false
        btnListen.text = "🎤 말로 명령하기"
        speechRecognizer?.stopListening()
    }
}
