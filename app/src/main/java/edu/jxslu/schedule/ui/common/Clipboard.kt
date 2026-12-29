package edu.jxslu.schedule.ui.common

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context

/** 复制纯文本到系统剪贴板；label 会出现在 Android 13+ 的「已复制」提示里。 */
fun copyPlainText(context: Context, label: String, text: String, sensitive: Boolean = false) {
    val clip = ClipData.newPlainText(label, text)
    if (sensitive) {
        clip.description.extras = android.os.PersistableBundle().apply {
            putBoolean("android.content.extra.IS_SENSITIVE", true)
        }
    }
    context.getSystemService(ClipboardManager::class.java)?.setPrimaryClip(clip)
}
