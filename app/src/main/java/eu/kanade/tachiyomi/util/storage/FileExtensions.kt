package eu.kanade.tachiyomi.util.storage

import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import android.os.Build
import androidx.core.content.FileProvider
import androidx.core.net.toFile
import com.hippo.unifile.UniFile
import eu.kanade.tachiyomi.BuildConfig
import java.io.File

/**
 * Returns the uri of a file
 *
 * @param context context of application
 */
fun File.getUriCompat(context: Context): Uri {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
        FileProvider.getUriForFile(context, BuildConfig.APPLICATION_ID + ".provider", this)
    } else {
        Uri.fromFile(this)
    }
}

/**
 * Returns a uri other apps can open. Files in a folder picked by the user already have one.
 *
 * @param context context of application
 */
fun UniFile.getUriCompat(context: Context): Uri {
    return if (uri.scheme == ContentResolver.SCHEME_FILE) uri.toFile().getUriCompat(context) else uri
}
