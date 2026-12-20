package me.jitish.gymuu

import android.app.Activity
import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.result.contract.ActivityResultContract
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.IntentCompat

internal object FilePicker : ActivityResultContract<Unit, Uri?>() {
    override fun createIntent(context: Context, input: Unit): Intent {
        // A media-only MIME filter can redirect GET_CONTENT back to Photos, hiding file managers.
        val files = ActivityResultContracts.GetContent().createIntent(context, "*/*")
        return Intent.createChooser(files, null)
    }

    override fun parseResult(resultCode: Int, intent: Intent?): Uri? =
        intent?.data?.takeIf { resultCode == Activity.RESULT_OK && it.scheme == ContentResolver.SCHEME_CONTENT }
}

internal fun Intent.incomingBackup(): Uri? {
    val uri = when (action) {
        Intent.ACTION_VIEW -> data
        Intent.ACTION_SEND -> IntentCompat.getParcelableExtra(this, Intent.EXTRA_STREAM, Uri::class.java)
        else -> null
    }
    return uri?.takeIf { it.scheme == ContentResolver.SCHEME_CONTENT && !it.authority.isNullOrBlank() }
}
