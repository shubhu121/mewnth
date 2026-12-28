package app.mewnth.platform

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.platform.Font
import app.cash.sqldelight.db.SqlDriver
import app.cash.sqldelight.driver.native.NativeSqliteDriver
import app.mewnth.db.MewnthDatabase
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.usePinned
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.FilterMipmap
import org.jetbrains.skia.FilterMode
import org.jetbrains.skia.Image
import org.jetbrains.skia.ImageInfo
import org.jetbrains.skia.MipmapMode
import platform.Foundation.NSBundle
import platform.Foundation.NSData
import platform.Foundation.NSUserDefaults
import platform.Foundation.dataWithContentsOfFile
import platform.posix.memcpy

class IosPlatform(private val onWidgetsChanged: () -> Unit) : Platform {
    override val preferences: Preferences = object : Preferences {
        private val stored = NSUserDefaults.standardUserDefaults
        override fun get(key: String): String? = stored.stringForKey(key)
        override fun set(key: String, value: String?) = stored.setObject(value, key)
    }
    override val deviceCalendars: DeviceCalendars = IosCalendars()
    override val reminders: Reminders = IosReminders(::locale)

    override fun openDatabase(): SqlDriver = NativeSqliteDriver(MewnthDatabase.Schema, "mewnth.db")

    override fun readAsset(path: String): ByteArray {
        val file = NSBundle.mainBundle.resourcePath + "/compose-resources/composeResources/app.mewnth.resources/files/" + path
        return checkNotNull(NSData.dataWithContentsOfFile(file)) { "Missing $path" }.toByteArray()
    }

    override fun decodeImage(bytes: ByteArray, maxWidth: Int, drawable: Boolean): ImageBitmap {
        val image = Image.makeFromEncoded(bytes)
        val width = minOf(maxWidth, image.width)
        val bitmap = Bitmap().apply { allocPixels(ImageInfo.makeN32Premul(width, image.height * width / image.width)) }
        image.scalePixels(checkNotNull(bitmap.peekPixels()), FilterMipmap(FilterMode.LINEAR, MipmapMode.LINEAR), false)
        return Image.makeFromBitmap(bitmap.setImmutable()).toComposeImageBitmap()
    }

    override fun fontFamily(assetPath: String): FontFamily = FontFamily(Font(assetPath, readAsset(assetPath)))

    override fun locale(): LocaleInfo = IosLocale()

    override fun refreshWidgets() = onWidgetsChanged()
}

@OptIn(ExperimentalForeignApi::class)
private fun NSData.toByteArray(): ByteArray {
    val copy = ByteArray(length.toInt())
    if (copy.isNotEmpty()) copy.usePinned { memcpy(it.addressOf(0), bytes, length) }
    return copy
}
