package com.voicecontrol.app

import android.content.Context
import android.content.Intent
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.os.Build
import android.provider.MediaStore
import android.provider.Settings

class CommandRouter(private val context: Context) {

    fun execute(rawText: String): String {
        val text = rawText.trim()
        val norm = text.replace("\\s+".toRegex(), "").lowercase()
        val svc = VoiceAccessibilityService.instance

        return when {
            containsAny(norm, "뒤로", "뒤로가기", "이전화면") ->
                withService(svc) { if (it.goBack()) "뒤로 이동했어요." else "뒤로 이동하지 못했어요." }

            containsAny(norm, "홈", "홈화면", "바탕화면") ->
                withService(svc) { if (it.goHome()) "홈 화면으로 이동했어요." else "홈으로 이동하지 못했어요." }

            containsAny(norm, "최근앱", "열린앱", "멀티태스킹") ->
                withService(svc) { if (it.openRecents()) "최근 앱 화면을 열었어요." else "최근 앱을 열지 못했어요." }

            containsAny(norm, "알림창", "알림내려", "알림열어") ->
                withService(svc) { if (it.openNotifications()) "알림창을 내렸어요." else "알림창을 열지 못했어요." }

            containsAny(norm, "빠른설정", "상단바내려", "컨트롤센터") ->
                withService(svc) { if (it.openQuickSettings()) "빠른 설정을 열었어요." else "빠른 설정을 열지 못했어요." }

            containsAny(norm, "스크린샷", "화면캡처", "캡처해", "캡쳐해") ->
                withService(svc) { if (it.takeScreenshotAction()) "화면을 캡처했어요." else "이 안드로이드 버전에서는 지원되지 않아요." }

            containsAny(norm, "화면잠금", "화면잠가", "화면꺼") ->
                withService(svc) { if (it.lockScreenAction()) "화면을 잠갔어요." else "이 안드로이드 버전에서는 지원되지 않아요." }

            containsAny(norm, "아래로스크롤", "아래로내려", "밑으로내려", "스크롤다운") ->
                withService(svc) { if (it.scrollDown()) "아래로 스크롤했어요." else "스크롤하지 못했어요." }

            containsAny(norm, "위로스크롤", "위로올려", "스크롤업") ->
                withService(svc) { if (it.scrollUp()) "위로 스크롤했어요." else "스크롤하지 못했어요." }

            text.endsWith("눌러") || text.endsWith("클릭") || text.endsWith("눌러줘") || text.endsWith("클릭해") -> {
                val target = text
                    .removeSuffix("눌러줘")
                    .removeSuffix("클릭해")
                    .removeSuffix("눌러")
                    .removeSuffix("클릭")
                    .trim()
                withService(svc) {
                    if (it.clickByText(target)) "'$target' 항목을 눌렀어요."
                    else "화면에서 '$target' 버튼을 찾지 못했어요."
                }
            }

            containsAny(norm, "소리키워", "볼륨올려", "소리크게") -> adjustVolume(AudioManager.ADJUST_RAISE, "볼륨을 올렸어요.")
            containsAny(norm, "소리줄여", "볼륨내려", "소리작게") -> adjustVolume(AudioManager.ADJUST_LOWER, "볼륨을 내렸어요.")
            containsAny(norm, "무음", "소리꺼", "음소거") -> adjustVolume(AudioManager.ADJUST_MUTE, "무음으로 전환했어요.")
            containsAny(norm, "소리켜", "음소거해제") -> adjustVolume(AudioManager.ADJUST_UNMUTE, "소리를 다시 켰어요.")

            containsAny(norm, "손전등켜", "플래시켜", "후레쉬켜") -> setTorch(true)
            containsAny(norm, "손전등꺼", "플래시꺼", "후레쉬꺼") -> setTorch(false)

            containsAny(norm, "와이파이", "wifi") -> openWifiPanel()
            containsAny(norm, "블루투스") -> openSettings(Settings.ACTION_BLUETOOTH_SETTINGS, "블루투스 설정을 열었어요.")
            containsAny(norm, "설정열어", "설정") -> openSettings(Settings.ACTION_SETTINGS, "설정 화면을 열었어요.")

            containsAny(norm, "카톡", "카카오톡") -> launchPackage("com.kakao.talk", "카카오톡")
            containsAny(norm, "티맵", "tmap") -> launchPackage("com.skt.tmap.ku", "티맵")
            containsAny(norm, "네이버지도") -> launchPackage("com.nhn.android.nmap", "네이버 지도")
            containsAny(norm, "유튜브", "youtube") -> launchPackage("com.google.android.youtube", "유튜브")
            containsAny(norm, "카메라") -> startIntent(Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA), "카메라를 열었어요.")
            containsAny(norm, "전화") -> startIntent(Intent(Intent.ACTION_DIAL), "전화 앱을 열었어요.")

            else -> "아직 등록되지 않은 명령이에요: '$text'"
        }
    }

    private fun containsAny(text: String, vararg keywords: String): Boolean =
        keywords.any { text.contains(it) }

    private fun withService(
        svc: VoiceAccessibilityService?,
        block: (VoiceAccessibilityService) -> String
    ): String {
        return if (svc == null) {
            "먼저 상단의 '접근성 설정 열기'에서 [말로 제어]를 켜 주세요."
        } else {
            block(svc)
        }
    }

    private fun adjustVolume(direction: Int, message: String): String {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        am.adjustStreamVolume(AudioManager.STREAM_MUSIC, direction, AudioManager.FLAG_SHOW_UI)
        return message
    }

    private fun setTorch(on: Boolean): String {
        return try {
            val cm = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
            val cameraId = cm.cameraIdList.firstOrNull { id ->
                cm.getCameraCharacteristics(id).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            } ?: return "손전등을 지원하는 카메라를 찾지 못했어요."
            cm.setTorchMode(cameraId, on)
            if (on) "손전등을 켰어요." else "손전등을 껐어요."
        } catch (e: Exception) {
            "손전등 제어 실패: ${e.localizedMessage}"
        }
    }

    private fun openWifiPanel(): String {
        val action = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            Settings.Panel.ACTION_WIFI
        } else {
            Settings.ACTION_WIFI_SETTINGS
        }
        return openSettings(action, "와이파이 설정을 열었어요.")
    }

    private fun openSettings(action: String, message: String): String {
        return startIntent(Intent(action), message)
    }

    private fun launchPackage(pkg: String, label: String): String {
        val intent = context.packageManager.getLaunchIntentForPackage(pkg)
            ?: return "$label 앱이 설치되어 있지 않아요."
        return startIntent(intent, "$label 앱을 열었어요.")
    }

    private fun startIntent(intent: Intent, message: String): String {
        return try {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
            message
        } catch (e: Exception) {
            "실행하지 못했어요: ${e.localizedMessage}"
        }
    }
}
