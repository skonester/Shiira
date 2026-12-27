package com.skonester.shiira.browser.devices

import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import com.skonester.shiira.browser.MainActivity

/** "Send to device" in Android's share sheet: opens PairDrop with the shared page ready to send. */
class DevicesActionActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val url = intent?.takeIf { it.action == Intent.ACTION_SEND }
            ?.let { PairDrop.urlInSharedText(it.getStringExtra(Intent.EXTRA_TEXT)) }
        if (url == null) {
            Toast.makeText(this, "Shiira can only send web pages from here", Toast.LENGTH_LONG).show()
        } else {
            startActivity(
                Intent(this, MainActivity::class.java)
                    .setAction(ACTION_SEND_PAGE)
                    .putExtra(Intent.EXTRA_TEXT, url)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }
        finish()
    }

    companion object {
        const val ACTION_SEND_PAGE = "com.skonester.shiira.browser.action.SEND_PAGE_TO_DEVICE"
    }
}
