package app.mewnth.android

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** Numbers from the last test, kept in the app's own storage. They hold timings only, never calendar contents. */
class Measurements(context: Context) {
    private val file = File(context.filesDir, "measurements.json")

    class Start(val firstPageMs: Long, val pictureMs: Long)

    class Turns(val theme: String, val frames: Int, val late: Int, val worstMs: Float, val typicalMs: Float, val hertz: Int)

    fun clear() {
        file.delete()
    }

    fun add(start: Start) = append("starts", JSONObject().put("page", start.firstPageMs).put("picture", start.pictureMs))

    fun add(turns: Turns) = append(
        "turns",
        JSONObject().put("theme", turns.theme).put("frames", turns.frames).put("late", turns.late)
            .put("worst", turns.worstMs.toDouble()).put("typical", turns.typicalMs.toDouble()).put("hertz", turns.hertz),
    )

    fun starts(): List<Start> = list("starts") { Start(getLong("page"), getLong("picture")) }

    fun turns(): List<Turns> = list("turns") {
        Turns(
            getString("theme"), getInt("frames"), getInt("late"),
            getDouble("worst").toFloat(), getDouble("typical").toFloat(), getInt("hertz"),
        )
    }

    private fun append(name: String, entry: JSONObject) {
        val all = read()
        all.put(name, (all.optJSONArray(name) ?: JSONArray()).put(entry))
        file.writeText(all.toString())
    }

    private fun <T> list(name: String, entry: JSONObject.() -> T): List<T> {
        val array = read().optJSONArray(name) ?: return emptyList()
        return List(array.length()) { array.getJSONObject(it).entry() }
    }

    private fun read(): JSONObject = if (file.exists()) JSONObject(file.readText()) else JSONObject()
}
