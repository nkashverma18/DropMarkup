package com.dropmarkup.app.data

import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

enum class ElementType { TEXT, IMAGE, SHAPE, BUTTON, CAROUSEL }

data class ElementModel(
    val id: String = UUID.randomUUID().toString(),
    var type: ElementType = ElementType.TEXT,
    var text: String = "Your text",
    var x: Float = 0.12f,
    var y: Float = 0.12f,
    var width: Float = 0.72f,
    var height: Float = 0.12f,
    var color: String = "#17191B",
    var fill: String = "#FFFFFF",
    var fontSize: Float = 28f,
    var fontFamily: String = "sans-serif",
    var fontAssetPath: String = "",
    var textGradientColors: MutableList<String> = mutableListOf(),
    var gradientTargetText: String = "",
    var animatedGradient: Boolean = false,
    var rotation: Float = 0f,
    var opacity: Float = 1f,
    var locked: Boolean = false,
    var radius: Float = 14f,
    var assetPath: String = "",
    var actionType: String = "none",
    var actionValue: String = "",
    var animation: String = "fadeInUp",
    var carouselStyle: String = "coverflow",
    var carouselItems: MutableList<String> = mutableListOf(),
    var durationMs: Int = 700,
    var visibleMobile: Boolean = true,
    var visibleDesktop: Boolean = true
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id); put("type", type.name); put("text", text); put("x", x); put("y", y)
        put("width", width); put("height", height); put("color", color); put("fill", fill)
        put("fontSize", fontSize); put("fontFamily", fontFamily); put("fontAssetPath", fontAssetPath); put("textGradientColors", JSONArray(textGradientColors)); put("gradientTargetText", gradientTargetText); put("animatedGradient", animatedGradient); put("rotation", rotation); put("opacity", opacity); put("locked", locked); put("radius", radius); put("assetPath", assetPath)
        put("actionType", actionType); put("actionValue", actionValue); put("animation", animation); put("carouselStyle", carouselStyle); put("carouselItems", JSONArray(carouselItems))
        put("durationMs", durationMs); put("visibleMobile", visibleMobile); put("visibleDesktop", visibleDesktop)
    }
    companion object {
        fun fromJson(o: JSONObject) = ElementModel(
            id = o.optString("id", UUID.randomUUID().toString()),
            type = runCatching { ElementType.valueOf(o.optString("type", "TEXT")) }.getOrDefault(ElementType.TEXT),
            text = o.optString("text", ""), x = o.optDouble("x", .12).toFloat(), y = o.optDouble("y", .12).toFloat(),
            width = o.optDouble("width", .72).toFloat(), height = o.optDouble("height", .12).toFloat(),
            color = o.optString("color", "#17191B"), fill = o.optString("fill", "#FFFFFF"),
            fontSize = o.optDouble("fontSize", 28.0).toFloat(), fontFamily = o.optString("fontFamily", "sans-serif"), fontAssetPath = o.optString("fontAssetPath", ""), textGradientColors = mutableListOf<String>().apply { val ga = o.optJSONArray("textGradientColors") ?: JSONArray(); for (i in 0 until ga.length()) add(ga.optString(i)) }, gradientTargetText = o.optString("gradientTargetText", ""), animatedGradient = o.optBoolean("animatedGradient", false), rotation = o.optDouble("rotation", 0.0).toFloat(), opacity = o.optDouble("opacity", 1.0).toFloat(), locked = o.optBoolean("locked", false), radius = o.optDouble("radius", 14.0).toFloat(),
            assetPath = o.optString("assetPath", ""), actionType = o.optString("actionType", "none"),
            actionValue = o.optString("actionValue", ""), animation = o.optString("animation", "fadeInUp"), carouselStyle = o.optString("carouselStyle", "coverflow"),
            carouselItems = mutableListOf<String>().apply { val ca = o.optJSONArray("carouselItems") ?: JSONArray(); for (i in 0 until ca.length()) add(ca.optString(i)) },
            durationMs = o.optInt("durationMs", 700), visibleMobile = o.optBoolean("visibleMobile", true),
            visibleDesktop = o.optBoolean("visibleDesktop", true)
        )
    }
}

data class ProjectDocument(
    val id: String = UUID.randomUUID().toString(),
    var name: String = "Untitled website",
    var updatedAt: Long = System.currentTimeMillis(),
    var background: String = "#FFFFFF",
    var backgroundMode: String = "solid",
    var gradientColors: MutableList<String> = mutableListOf("#F7F7F4", "#E9E6DF"),
    var lightColor: String = "#E6B89C",
    var lightX: Float = 0.68f,
    var lightY: Float = 0.22f,
    var lightSize: Float = 0.70f,
    var lightIntensity: Float = 0.33f,
    var gradientAngle: Int = 135,
    var mobileElements: MutableList<ElementModel> = mutableListOf(),
    var desktopElements: MutableList<ElementModel> = mutableListOf(),
    var artifacts: MutableList<String> = mutableListOf()
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id); put("name", name); put("updatedAt", updatedAt); put("background", background)
        put("backgroundMode", backgroundMode); put("gradientColors", JSONArray(gradientColors)); put("lightColor", lightColor); put("lightX", lightX); put("lightY", lightY); put("lightSize", lightSize); put("lightIntensity", lightIntensity); put("gradientAngle", gradientAngle)
        put("mobileElements", JSONArray().apply { mobileElements.forEach { put(it.toJson()) } })
        put("desktopElements", JSONArray().apply { desktopElements.forEach { put(it.toJson()) } })
        put("artifacts", JSONArray(artifacts))
    }
    companion object {
        fun fromJson(o: JSONObject): ProjectDocument {
            fun elements(key: String) = mutableListOf<ElementModel>().apply {
                val a = o.optJSONArray(key) ?: JSONArray()
                for (i in 0 until a.length()) a.optJSONObject(i)?.let { add(ElementModel.fromJson(it)) }
            }
            val colors = mutableListOf<String>()
            val ca = o.optJSONArray("gradientColors") ?: JSONArray()
            for (i in 0 until ca.length()) colors.add(ca.optString(i))
            val artifacts = mutableListOf<String>()
            val aa = o.optJSONArray("artifacts") ?: JSONArray()
            for (i in 0 until aa.length()) artifacts.add(aa.optString(i))
            return ProjectDocument(
                id = o.optString("id", UUID.randomUUID().toString()), name = o.optString("name", "Untitled website"),
                updatedAt = o.optLong("updatedAt", System.currentTimeMillis()), background = o.optString("background", "#FFFFFF"),
                backgroundMode = o.optString("backgroundMode", "solid"), gradientColors = colors.ifEmpty { mutableListOf("#F7F7F4", "#E9E6DF") },
                lightColor = o.optString("lightColor", "#E6B89C"), lightX = o.optDouble("lightX", .68).toFloat(), lightY = o.optDouble("lightY", .22).toFloat(), lightSize = o.optDouble("lightSize", .70).toFloat(), lightIntensity = o.optDouble("lightIntensity", .33).toFloat(), gradientAngle = o.optInt("gradientAngle", 135), mobileElements = elements("mobileElements"),
                desktopElements = elements("desktopElements"), artifacts = artifacts
            )
        }
    }
}
