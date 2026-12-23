package cc.samlab.ticket.ui.home

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import cc.samlab.ticket.R

internal const val ANDROID_LATEST_RELEASE =
    "https://github.com/sam28403/CRTicket-Android/releases/latest"

internal fun shareApp(context: Context) {
    val text = context.getString(
        R.string.about_share_text,
        "https://sam28403.github.io/",
        "https://github.com/sam28403/CRTicket/releases/latest",
        ANDROID_LATEST_RELEASE,
    )
    context.getSystemService(ClipboardManager::class.java)
        ?.setPrimaryClip(ClipData.newPlainText("CRTicket", text))

    val send = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, text)
    }
    context.startActivity(Intent.createChooser(send, null))
}
