package at.elitezettl.kanban.client

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalFontFamilyResolver
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.platform.Font
import at.elitezettl.kanban.client.markdown.IconFonts
import at.elitezettl.kanban.client.markdown.LocalIconFonts
import at.elitezettl.kanban.client.markdown.fontCoverage
import at.elitezettl.kanban.client.resources.NotoColorEmoji
import at.elitezettl.kanban.client.resources.NotoSansCyrillic_Bold
import at.elitezettl.kanban.client.resources.NotoSansCyrillic_Medium
import at.elitezettl.kanban.client.resources.NotoSansCyrillic_Regular
import at.elitezettl.kanban.client.resources.NotoSansSymbols2_Regular
import at.elitezettl.kanban.client.resources.Res
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.ExperimentalResourceApi
import org.jetbrains.compose.resources.getFontResourceBytes
import org.jetbrains.compose.resources.getSystemResourceEnvironment
import org.jetbrains.compose.resources.preloadFont

/**
 * Shows [content] once the Cyrillic subsets of Noto Sans are registered as fallback fonts, so Ukrainian texts are drawn
 * from the client's own files: without a preloaded font for a missing glyph the Wasm runtime tries to download one,
 * which the CSP blocks. The default font stays for every other character. After [FALLBACK_FONT_TIMEOUT_MILLIS] the
 * content is shown anyway (Latin texts do not need the fonts).
 *
 * Once the content is shown, [LoadIconFonts] adds the emoji and symbol fonts in the background and then provides them
 * as [LocalIconFonts].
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
    var iconFonts by remember { mutableStateOf<IconFonts?>(null) }
    if (ready) {
        CompositionLocalProvider(LocalIconFonts provides iconFonts) { content() }
        LoadIconFonts { iconFonts = it }
    }
}

/**
 * Registers Noto Color Emoji (COLRv1, about 5 MB) and Noto Sans Symbols 2 as fallback fonts, [ICON_FONT_DELAY_MILLIS]
 * after the first screen so they do not hold it up. Until then emoji and symbols in card texts are drawn as boxes.
 * [onLoaded] then gets both fonts with the symbol font's coverage: card texts put them on their emoji and symbols
 * (`withIconFonts`), which also makes Compose lay them out again, so the boxes turn into icons without a reload. A failed download is tried again
 * after [ICON_FONT_RETRY_MILLIS].
 */
@OptIn(ExperimentalResourceApi::class)
@Composable
private fun LoadIconFonts(onLoaded: (IconFonts) -> Unit) {
    val resolver = LocalFontFamilyResolver.current
    LaunchedEffect(resolver) {
        delay(ICON_FONT_DELAY_MILLIS)
        while (true) {
            try {
                val environment = getSystemResourceEnvironment()
                val emoji = Font("NotoColorEmoji", getFontResourceBytes(environment, Res.font.NotoColorEmoji))
                val symbolBytes = getFontResourceBytes(environment, Res.font.NotoSansSymbols2_Regular)
                val symbols = Font("NotoSansSymbols2", symbolBytes)
                resolver.preload(FontFamily(emoji, symbols))
                onLoaded(IconFonts(FontFamily(emoji), FontFamily(symbols), fontCoverage(symbolBytes)))
                return@LaunchedEffect
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Offline or a deploy in progress: the icons stay boxes until the next try
                delay(ICON_FONT_RETRY_MILLIS)
            }
        }
    }
}

private const val FALLBACK_FONT_TIMEOUT_MILLIS = 5_000L
private const val ICON_FONT_DELAY_MILLIS = 1_500L
private const val ICON_FONT_RETRY_MILLIS = 60_000L
