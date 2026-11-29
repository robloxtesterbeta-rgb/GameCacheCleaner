package com.example.gamecachecleaner

import android.accessibilityservice.AccessibilityService
import android.os.Handler
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

class CacheCleanerService : AccessibilityService() {

    companion object {
        var isCleaning = false
        var onStepFinished: (() -> Unit)? = null
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (!isCleaning) return
        val rootNode = rootInActiveWindow ?: return

        val directCacheWords = listOf("Очистить кэш", "Clear cache", "Очистить")
        for (word in directCacheWords) {
            val nodes = rootNode.findAccessibilityNodeInfosByText(word)
            for (node in nodes) {
                if (node.isEnabled && performClick(node)) {
                    Handler(mainLooper).postDelayed({
                        rootInActiveWindow?.let { dialogRoot ->
                            clickNodeByText(dialogRoot, "ОК") || clickNodeByText(dialogRoot, "OK")
                        }
                        onStepFinished?.invoke()
                    }, 450)
                    return
                }
            }
        }

        val storageWords = listOf("Хранилище", "Память", "Хранилище и кэш", "Storage", "Storage & cache")
        for (word in storageWords) {
            if (clickNodeByText(rootNode, word)) return
        }
    }

    private fun clickNodeByText(root: AccessibilityNodeInfo, text: String): Boolean {
        val nodes = root.findAccessibilityNodeInfosByText(text)
        for (node in nodes) {
            if (performClick(node)) return true
        }
        return false
    }

    private fun performClick(node: AccessibilityNodeInfo?): Boolean {
        var current = node
        while (current != null) {
            if (current.isClickable) {
                current.performAction(AccessibilityNodeInfo.ACTION_CLICK)
                return true
            }
            current = current.parent
        }
        return false
    }

    override fun onInterrupt() {
        isCleaning = false
    }
}
