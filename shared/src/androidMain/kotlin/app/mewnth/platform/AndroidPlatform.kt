package app.mewnth.platform

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.core.content.edit
import app.cash.sqldelight.db.SqlDriver
import app.cash.sqldelight.driver.android.AndroidSqliteDriver
import app.mewnth.db.MewnthDatabase

class AndroidPlatform(
    private val context: Context,
    override val reminders: Reminders,
    private val permissions: PermissionRequester,
    private val onWidgetsChanged: () -> Unit,
) : Platform {
    override val preferences: Preferences = StoredPreferences(context)
    override val deviceCalendars: DeviceCalendars = AndroidCalendars(context, permissions)

    override fun openDatabase(): SqlDriver = AndroidSqliteDriver(MewnthDatabase.Schema, context, "mewnth.db")

    override fun readAsset(path: String): ByteArray = context.assets.open(AssetRoot + path).use { it.readBytes() }

    override fun decodeImage(bytes: ByteArray, maxWidth: Int, drawable: Boolean): ImageBitmap {
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
        options.inJustDecodeBounds = false
        options.inPreferredConfig = if (drawable) Bitmap.Config.HARDWARE else Bitmap.Config.ARGB_8888
        if (options.outWidth > maxWidth) {
            options.inScaled = true
            options.inDensity = options.outWidth
            options.inTargetDensity = maxWidth
        }
        return checkNotNull(BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)) { "Unreadable image" }.asImageBitmap()
    }

    override fun fontFamily(assetPath: String): FontFamily = FontFamily(Font(AssetRoot + assetPath, context.assets))

    override fun locale(): LocaleInfo = AndroidLocale(context)

    override fun refreshWidgets() = onWidgetsChanged()

    private companion object {
        const val AssetRoot = "composeResources/app.mewnth.resources/files/"
    }
}

/** Asks for a permission from whichever activity is on screen. */
interface PermissionRequester {
    suspend fun request(permission: String): Boolean
}

private class StoredPreferences(context: Context) : Preferences {
    private val stored = context.getSharedPreferences("mewnth", Context.MODE_PRIVATE)

    override fun get(key: String): String? = stored.getString(key, null)

    override fun set(key: String, value: String?) = stored.edit { if (value == null) remove(key) else putString(key, value) }
}
