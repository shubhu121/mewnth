package app.mewnth.theme

import androidx.compose.ui.graphics.Color
import kotlinx.datetime.YearMonth
import kotlinx.datetime.number
import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder

@Serializable
data class ThemePack(
    val id: String,
    val name: String,
    val tagline: String,
    val layout: LayoutKind,
    val fonts: ThemeFonts,
    val months: List<MonthStyle>,
    val stickers: List<String> = emptyList(),
) {
    init {
        require(months.size == 12) { "Theme $id has ${months.size} months" }
    }

    fun style(month: YearMonth): MonthStyle = months[month.month.number - 1]
}

@Serializable
enum class LayoutKind {
    @SerialName("card") Card,
    @SerialName("postcard") Postcard,
    @SerialName("stand") Stand,
    @SerialName("split") Split,
    @SerialName("strip") Strip,
}

@Serializable
data class ThemeFonts(val title: String, val grid: String)

@Serializable
data class MonthStyle(
    val art: String,
    val back: String? = null,
    /** Lettering for this month's title only. The pack's title font is used without it. */
    val titleFont: String? = null,
    val paper: HexColor,
    val ink: HexColor,
    val accent: HexColor,
    val weekend: HexColor,
    val todayFill: HexColor,
    val todayInk: HexColor,
    val backdrop: HexColor,
)

typealias HexColor = @Serializable(HexColorSerializer::class) Color

object HexColorSerializer : KSerializer<Color> {
    override val descriptor = PrimitiveSerialDescriptor("HexColor", PrimitiveKind.STRING)

    override fun deserialize(decoder: Decoder): Color {
        val hex = decoder.decodeString().removePrefix("#")
        require(hex.length == 6) { "Expected #RRGGBB, got #$hex" }
        return Color(0xFF000000 or hex.toLong(16))
    }

    override fun serialize(encoder: Encoder, value: Color) {
        val rgb = (value.value shr 32).toLong() and 0xFFFFFF
        encoder.encodeString("#" + rgb.toString(16).padStart(6, '0'))
    }
}
