package com.example.service

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.AccessibilityServiceInfo
import android.content.Context
import android.provider.Settings
import android.text.TextUtils
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.lang.ref.WeakReference

class ScreenReaderAccessibilityService : AccessibilityService() {

    override fun onServiceConnected() {
        super.onServiceConnected()
        serviceRef = WeakReference(this)
        _isConnected.value = true
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit

    override fun onInterrupt() = Unit

    override fun onDestroy() {
        super.onDestroy()
        if (serviceRef?.get() == this) {
            serviceRef = null
        }
        _isConnected.value = false
    }

    fun captureFullScreenText(): List<String> {
        val collectedLines = mutableListOf<String>()
        val seen = HashSet<String>()

        val activeWindows = runCatching { windows }.getOrNull().orEmpty()
        if (activeWindows.isNotEmpty()) {
            // Prefer application windows (skip system navigation/status bars and floating overlay windows)
            val appWindows = activeWindows.filter { window ->
                val rootPkg = window.root?.packageName?.toString()
                window.type == android.view.accessibility.AccessibilityWindowInfo.TYPE_APPLICATION &&
                    rootPkg != "com.android.systemui"
            }
            val targetWindows = if (appWindows.isNotEmpty()) appWindows else activeWindows
            for (win in targetWindows) {
                val root = win.root ?: continue
                collectNodeText(root, collectedLines, seen)
            }
        }

        if (collectedLines.isEmpty()) {
            rootInActiveWindow?.let { root ->
                collectNodeText(root, collectedLines, seen)
            }
        }

        return chunkLinesForTts(collectedLines)
    }

    private fun collectNodeText(
        node: AccessibilityNodeInfo,
        out: MutableList<String>,
        seen: MutableSet<String>
    ) {
        if (!node.isVisibleToUser) return

        val rawText = node.text?.toString()?.trim().orEmpty()
        val rawDesc = node.contentDescription?.toString()?.trim().orEmpty()
        val candidate = when {
            rawText.isNotEmpty() -> rawText
            rawDesc.isNotEmpty() -> rawDesc
            else -> ""
        }

        if (candidate.isNotEmpty() && !isNoiseLabel(candidate)) {
            val normalized = candidate.replace(Regex("\\s+"), " ").trim()
            if (normalized.isNotEmpty() && seen.add(normalized)) {
                out.add(normalized)
            }
        }

        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            collectNodeText(child, out, seen)
        }
    }

    private fun isNoiseLabel(text: String): Boolean {
        if (text.length == 1 && !text[0].isLetterOrDigit()) return true
        return false
    }

    private fun chunkLinesForTts(lines: List<String>): List<String> {
        if (lines.isEmpty()) return emptyList()
        val chunks = mutableListOf<String>()
        val current = StringBuilder()

        for (line in lines) {
            if (current.isNotEmpty() && current.length + line.length + 2 > 360) {
                chunks.add(current.toString().trim())
                current.clear()
            }
            if (current.isNotEmpty()) current.append(" . ")
            current.append(line)
        }
        if (current.isNotEmpty()) {
            chunks.add(current.toString().trim())
        }
        return chunks
    }

    companion object {
        private var serviceRef: WeakReference<ScreenReaderAccessibilityService>? = null
        private val _isConnected = MutableStateFlow(false)
        val isConnected: StateFlow<Boolean> = _isConnected.asStateFlow()

        fun getInstance(): ScreenReaderAccessibilityService? = serviceRef?.get()

        fun isAccessibilityEnabledInSettings(context: Context): Boolean {
            if (_isConnected.value && serviceRef?.get() != null) return true
            val expectedComponent = "${context.packageName}/${ScreenReaderAccessibilityService::class.java.name}"
            val enabledServices = Settings.Secure.getString(
                context.contentResolver,
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
            ) ?: return false
            val splitter = TextUtils.SimpleStringSplitter(':')
            splitter.setString(enabledServices)
            while (splitter.hasNext()) {
                val component = splitter.next()
                if (component.equals(expectedComponent, ignoreCase = true)) {
                    return true
                }
            }
            return false
        }
    }
}
