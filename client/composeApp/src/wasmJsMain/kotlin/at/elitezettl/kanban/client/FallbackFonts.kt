package at.elitezettl.kanban.client

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalFontFamilyResolver
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import at.elitezettl.kanban.client.resources.NotoSansCyrillic_Bold
import at.elitezettl.kanban.client.resources.NotoSansCyrillic_Medium
import at.elitezettl.kanban.client.resources.NotoSansCyrillic_Regular
import at.elitezettl.kanban.client.resources.Res
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.ExperimentalResourceApi
import org.jetbrains.compose.resources.preloadFont

/**
 * Shows [content] once the Cyrillic subsets of Noto Sans are registered as fallback fonts, so Ukrainian texts are drawn
 * from the client's own files: without a preloaded font for a missing glyph the Wasm runtime tries to download one,
 * which the CSP blocks. The default font stays for every other character. After [FALLBACK_FONT_TIMEOUT_MILLIS] the
 * content is shown anyway (Latin texts do not need the fonts).
 */
@OptIn(ExperimentalResourceApi::class)
@Composable
fun WithFallbackFonts(content: @Composable () -> Unit) {
    val regular by preloadFont(Res.font.NotoSansCyrillic_Regular, FontWeight.Normal)
    val medium by preloadFont(Res.font.NotoSansCyrillic_Medium, FontWeight.Medium)
    val bold by preloadFont(Res.font.NotoSansCyrillic_Bold, FontWeight.Bold)
    val resolver = LocalFontFamilyResolver.current
    var ready by remember { mutableStateOf(false) }
    LaunchedEffect(regular, medium, bold) {
        val fonts = listOfNotNull(regular, medium, bold)
        if (fonts.size == 3) {
            resolver.preload(FontFamily(fonts))
            ready = true
        }
    }
    LaunchedEffect(Unit) {
        delay(FALLBACK_FONT_TIMEOUT_MILLIS)
        ready = true
    }
    if (ready) content()
}

private const val FALLBACK_FONT_TIMEOUT_MILLIS = 5_000L
