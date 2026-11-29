package app.spanda.ui.theme

import android.content.Context
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import app.spanda.data.Settings
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/** Colours and corner sizes read from design/tokens.json, the single design source. */
private class Tokens(private val root: JsonObject) {
    private fun colors(vararg path: String): Map<String, Color> {
        var node = root
        for (key in path) node = node[key]?.jsonObject ?: return emptyMap()
        return node.mapValues { Color(android.graphics.Color.parseColor(it.value.jsonPrimitive.content)) }
    }

    fun scheme(mode: String, character: String): Map<String, Color> {
        val base = colors("color", "schemes", mode)
        return if (character == Settings.SPIDER) base + colors("color", "characterOverrides", "spider", mode) else base
    }

    fun radius(name: String): Int = root.getValue("radius").jsonObject.getValue(name).jsonPrimitive.int

    companion object {
        private var cached: Tokens? = null

        @Synchronized
        fun load(context: Context): Tokens = cached ?: Tokens(
            Json.parseToJsonElement(context.assets.open("tokens.json").bufferedReader().use { it.readText() })
                .jsonObject,
        ).also { cached = it }
    }
}

private fun colorScheme(base: ColorScheme, c: Map<String, Color>): ColorScheme {
    fun of(name: String, fallback: Color) = c[name] ?: fallback
    return base.copy(
        primary = of("primary", base.primary),
        onPrimary = of("onPrimary", base.onPrimary),
        primaryContainer = of("primaryContainer", base.primaryContainer),
        onPrimaryContainer = of("onPrimaryContainer", base.onPrimaryContainer),
        secondary = of("secondary", base.secondary),
        onSecondary = of("onSecondary", base.onSecondary),
        secondaryContainer = of("secondaryContainer", base.secondaryContainer),
        onSecondaryContainer = of("onSecondaryContainer", base.onSecondaryContainer),
        tertiary = of("tertiary", base.tertiary),
        onTertiary = of("onTertiary", base.onTertiary),
        tertiaryContainer = of("tertiaryContainer", base.tertiaryContainer),
        onTertiaryContainer = of("onTertiaryContainer", base.onTertiaryContainer),
        error = of("error", base.error),
        onError = of("onError", base.onError),
        errorContainer = of("errorContainer", base.errorContainer),
        onErrorContainer = of("onErrorContainer", base.onErrorContainer),
        background = of("background", base.background),
        onBackground = of("onBackground", base.onBackground),
        surface = of("surface", base.surface),
        onSurface = of("onSurface", base.onSurface),
        surfaceVariant = of("surfaceVariant", base.surfaceVariant),
        onSurfaceVariant = of("onSurfaceVariant", base.onSurfaceVariant),
        surfaceContainerLowest = of("surfaceContainerLowest", base.surfaceContainerLowest),
        surfaceContainerLow = of("surfaceContainerLow", base.surfaceContainerLow),
        surfaceContainer = of("surfaceContainer", base.surfaceContainer),
        surfaceContainerHigh = of("surfaceContainerHigh", base.surfaceContainerHigh),
        surfaceContainerHighest = of("surfaceContainerHighest", base.surfaceContainerHighest),
        outline = of("outline", base.outline),
        outlineVariant = of("outlineVariant", base.outlineVariant),
        inverseSurface = of("inverseSurface", base.inverseSurface),
        inverseOnSurface = of("inverseOnSurface", base.inverseOnSurface),
        inversePrimary = of("inversePrimary", base.inversePrimary),
        scrim = of("scrim", base.scrim),
    )
}

/** [theme] is "system", "light", "dark" or "amoled". */
@Composable
fun SpandaTheme(theme: String, dynamicColor: Boolean, character: String, content: @Composable () -> Unit) {
    val context = LocalContext.current
    val tokens = remember { Tokens.load(context.applicationContext) }
    val systemDark = isSystemInDarkTheme()
    val mode = if (theme == "system") (if (systemDark) "dark" else "light") else theme
    val dark = mode != "light"
    val scheme = if (dynamicColor && Build.VERSION.SDK_INT >= 31) {
        val dynamic = if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        if (mode == "amoled") dynamic.copy(background = Color.Black, surface = Color.Black) else dynamic
    } else {
        colorScheme(if (dark) darkColorScheme() else lightColorScheme(), tokens.scheme(mode, character))
    }
    val shapes = Shapes(
        extraSmall = RoundedCornerShape(tokens.radius("xs").dp),
        small = RoundedCornerShape(tokens.radius("sm").dp),
        medium = RoundedCornerShape(tokens.radius("md").dp),
        large = RoundedCornerShape(tokens.radius("lg").dp),
        extraLarge = RoundedCornerShape(tokens.radius("xl").dp),
    )
    MaterialTheme(colorScheme = scheme, shapes = shapes, content = content)
}
