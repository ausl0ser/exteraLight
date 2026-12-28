/*

 This is the source code of exteraLight for Android.

 Licensed under the GNU GPL v. 3 or later.

*/

package com.exteragram.messenger.preferences.appearance

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import com.exteragram.messenger.exteralight.compose.ExteraIcons
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.graphics.ColorUtils
import androidx.graphics.shapes.Morph
import com.exteragram.messenger.exteralight.compose.ExteraComposeBottomSheet
import com.exteragram.messenger.exteralight.compose.ExteraThemeBridge
import com.exteragram.messenger.exteralight.compose.LocalExteraSafeInsets
import com.exteragram.messenger.exteralight.compose.MorphPolygonShape
import com.exteragram.messenger.exteralight.compose.RoundedPolygonShape
import com.exteragram.messenger.utils.ui.MonetUtils
import org.telegram.messenger.NotificationCenter
import org.telegram.messenger.R
import org.telegram.ui.ActionBar.BaseFragment
import org.telegram.ui.ActionBar.MonetAccentHelper
import org.telegram.ui.ActionBar.Theme
import org.telegram.ui.Components.BulletinFactory

class MonetPaletteSheet(
    private val fragment: BaseFragment,
    private val themeInfo: Theme.ThemeInfo,
    private val isNight: Boolean,
) : ExteraComposeBottomSheet(fragment, needFocus = false) {

    companion object {
        private const val TARGET_ACCENT = 0
        private const val TARGET_GRADIENT = 1
        private const val TARGET_WALLPAPER = 2
        private const val TARGET_SURFACE = 3
    }

    private data class FamilyMeta(val prefix: String, val title: String, val subtitle: String)
    private data class SemanticRoleMeta(val label: String, val darkToken: String, val lightToken: String)
    private data class PresetMeta(
        val title: String,
        val accentDark: String,
        val accentLight: String,
        val gradDark: String? = null,
        val gradLight: String? = null,
        val wallDark: String? = null,
        val wallLight: String? = null,
        val surfDark: String? = null,
        val surfLight: String? = null,
    )

    private val families = buildList {
        add(FamilyMeta("a1", "Primary · a1", "Основной акцент обоев"))
        add(FamilyMeta("a2", "Secondary · a2", "Мягкий тональный акцент"))
        add(FamilyMeta("a3", "Tertiary · a3", "Комплементарный акцент"))
        add(FamilyMeta("n1", "Neutral · n1", "Нейтральные оттенки фона"))
        add(FamilyMeta("n2", "Neutral Variant · n2", "Вариантные нейтральные"))
        if (MonetUtils.isErrorPaletteSupported()) {
            add(FamilyMeta("e", "Error · e", "Системная шкала ошибок (Android 15+)"))
        }
    }

    private val semanticAccentRoles = listOf(
        SemanticRoleMeta("Pri", "m3_primary_d", "m3_primary_l"),
        SemanticRoleMeta("PriC", "m3_primary_container_d", "m3_primary_container_l"),
        SemanticRoleMeta("PriF", "m3_primary_fixed", "m3_primary_fixed"),
        SemanticRoleMeta("Sec", "m3_secondary_d", "m3_secondary_l"),
        SemanticRoleMeta("SecC", "m3_secondary_container_d", "m3_secondary_container_l"),
        SemanticRoleMeta("Ter", "m3_tertiary_d", "m3_tertiary_l"),
        SemanticRoleMeta("TerC", "m3_tertiary_container_d", "m3_tertiary_container_l"),
        SemanticRoleMeta("TerF", "m3_tertiary_fixed", "m3_tertiary_fixed"),
        SemanticRoleMeta("Err", "m3_error_d", "m3_error_l"),
        SemanticRoleMeta("ErrC", "m3_error_container_d", "m3_error_container_l"),
    )

    private val semanticSurfaceRoles = listOf(
        SemanticRoleMeta("S0", "m3_surface_lowest_d", "m3_surface_lowest_l"),
        SemanticRoleMeta("Dim", "m3_surface_dim_d", "m3_surface_dim_l"),
        SemanticRoleMeta("S1", "m3_surface_low_d", "m3_surface_low_l"),
        SemanticRoleMeta("S2", "m3_surface_container_d", "m3_surface_container_l"),
        SemanticRoleMeta("S3", "m3_surface_high_d", "m3_surface_high_l"),
        SemanticRoleMeta("S4", "m3_surface_highest_d", "m3_surface_highest_l"),
        SemanticRoleMeta("Br", "m3_surface_bright_d", "m3_surface_bright_l"),
        SemanticRoleMeta("Var", "m3_surface_variant_d", "m3_surface_variant_l"),
    )

    private val presets = listOf(
        PresetMeta("M3 System", "m3_primary_d", "m3_primary_l", null, null, null, null, "m3_surface_container_d", "m3_surface_container_l"),
        PresetMeta("M3 Expressive", "m3_primary_d", "m3_primary_l", "m3_tertiary_d", "m3_tertiary_l", null, null, "m3_surface_low_d", "m3_surface_low_l"),
        PresetMeta("Vibrant", "a1_300", "a1_500", null, null, null, null, "a1_600", "a1_200"),
        PresetMeta("Tonal", "a2_200", "a2_600", null, null, null, null, "a2_600", "a2_200"),
        PresetMeta("Expressive", "a1_200", "a1_600", "a3_300", "a3_500", null, null, "n2_700", "n2_200"),
        PresetMeta("Botanical", "a3_200", "a3_600", "a2_300", "a2_500", null, null, "a3_600", "a3_200"),
        PresetMeta("Pastel", "a1_100", "a1_400", null, null, null, null, "n2_600", "n2_100"),
        PresetMeta("AMOLED", "a1_200", "a1_600", "a1_300", "a1_500", "mBlack", null, "mBlack", "n1_50"),
        PresetMeta("Northstar AMOLED", "m3_primary_container_d", "m3_primary_l", "m3_secondary_container_d", null, "mBlack", null, "mBlack", "m3_surface_container_l"),
        PresetMeta("Mono", "n1_300", "n1_700", null, null, "n1_800", "n1_100", "n1_700", "n1_100"),
    )

    @OptIn(ExperimentalMaterial3ExpressiveApi::class)
    @Composable
    override fun SheetContent() {
        val dark = themeInfo.isDark
        val existing = remember(themeInfo.getKey()) { MonetUtils.getCustomPalette(themeInfo.getKey()) }

        var selectedTarget by remember { mutableIntStateOf(TARGET_ACCENT) }
        var accentToken by remember { mutableStateOf(existing?.accentToken ?: if (dark) "m3_primary_d" else "m3_primary_l") }
        var gradientToken by remember { mutableStateOf(existing?.gradientToken) }
        var wallpaperToken by remember { mutableStateOf(existing?.wallpaperToken) }
        var surfaceToken by remember { mutableStateOf(existing?.surfaceToken) }

        fun applyLive() {
            MonetAccentHelper.applyCustomMonetPalette(themeInfo, isNight, accentToken, gradientToken, wallpaperToken, surfaceToken)
            NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.themeAccentListUpdated)
        }

        val scheme = MaterialTheme.colorScheme
        val bottomInset = LocalExteraSafeInsets.current.bottom

        val rawAccent = MonetUtils.getColor(accentToken).takeIf { it != 0 } ?: scheme.primary.toArgb()
        val accentColor = Color(rawAccent)
        val c2 = gradientToken?.let { MonetUtils.getColor(it) }?.takeIf { it != 0 }?.let { Color(it) } ?: accentColor
        val sColor = surfaceToken?.let { MonetUtils.getColor(it) }?.takeIf { it != 0 }
        val inBgColor = if (sColor != null) {
            Color(ColorUtils.blendARGB(scheme.surfaceContainerHigh.toArgb(), sColor, 0.28f))
        } else {
            scheme.surfaceContainerHigh
        }
        val onAccent = ExteraThemeBridge.contrastOnColor(accentColor)

        val activeToken = when (selectedTarget) {
            TARGET_ACCENT -> accentToken
            TARGET_GRADIENT -> gradientToken
            TARGET_WALLPAPER -> wallpaperToken
            TARGET_SURFACE -> surfaceToken
            else -> null
        }
        val canClearSecondary = (selectedTarget == TARGET_GRADIENT && gradientToken != null) ||
            (selectedTarget == TARGET_WALLPAPER && wallpaperToken != null) ||
            (selectedTarget == TARGET_SURFACE && surfaceToken != null)

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 18.dp + bottomInset),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .size(width = 36.dp, height = 4.dp)
                    .clip(RoundedCornerShape(50))
                    .background(scheme.outlineVariant.copy(alpha = 0.7f)),
            )

            // Header
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedPolygonShape(MaterialShapes.SoftBurst))
                        .background(accentColor.copy(alpha = 0.16f)),
                ) {
                    Icon(
                        imageVector = ExteraIcons.ColorLens,
                        contentDescription = null,
                        tint = accentColor,
                        modifier = Modifier.size(22.dp),
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Палитра Monet",
                        style = MaterialTheme.typography.titleMediumEmphasized,
                        color = scheme.onSurface,
                    )
                    Text(
                        text = "Оттенки Material You · ${themeInfo.name}",
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            // Live Chat Preview Card
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = scheme.surfaceContainerLow,
                border = BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.55f)),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = inBgColor,
                        ) {
                            Text(
                                text = "Входящее",
                                style = MaterialTheme.typography.bodySmall,
                                color = scheme.onSurface,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                            )
                        }
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(14.dp))
                                .background(Brush.linearGradient(listOf(accentColor, c2)))
                                .padding(horizontal = 14.dp, vertical = 7.dp),
                        ) {
                            Text(
                                text = "Исходящее сообщение",
                                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                                color = onAccent,
                            )
                        }
                    }

                    val gradPart = gradientToken ?: "нет"
                    val wallPart = wallpaperToken ?: "авто"
                    val surfPart = surfaceToken ?: "авто"
                    Text(
                        text = "Акцент: $accentToken · Град: $gradPart · Фон: $wallPart · Слои: $surfPart",
                        style = MaterialTheme.typography.labelSmall,
                        color = scheme.onSurfaceVariant,
                    )
                }
            }

            // Target Selector (SingleChoiceSegmentedButtonRow) + Clear button
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                val targetLabels = remember { listOf("Акцент", "Град.", "Фон", "Слои") }
                SingleChoiceSegmentedButtonRow(modifier = Modifier.weight(1f)) {
                    targetLabels.forEachIndexed { idx, label ->
                        SegmentedButton(
                            selected = idx == selectedTarget,
                            onClick = { selectedTarget = idx },
                            shape = SegmentedButtonDefaults.itemShape(index = idx, count = targetLabels.size),
                        ) {
                            Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
                if (canClearSecondary) {
                    FilledTonalIconButton(
                        onClick = {
                            when (selectedTarget) {
                                TARGET_WALLPAPER -> wallpaperToken = null
                                TARGET_SURFACE -> surfaceToken = null
                                else -> gradientToken = null
                            }
                            applyLive()
                        },
                    ) {
                        Icon(ExteraIcons.Close, contentDescription = "Сбросить слой")
                    }
                }
            }

            // Presets Strip
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                presets.forEach { preset ->
                    val aToken = if (dark) preset.accentDark else preset.accentLight
                    val gToken = if (dark) preset.gradDark else preset.gradLight
                    val wToken = if (dark) preset.wallDark else preset.wallLight
                    val sToken = if (dark) preset.surfDark else preset.surfLight
                    val c1Argb = MonetUtils.getColor(aToken)
                    val c1 = if (c1Argb != 0) Color(c1Argb) else scheme.primary
                    val c2Preset = gToken?.let { MonetUtils.getColor(it) }?.takeIf { it != 0 }?.let { Color(it) } ?: c1
                    val isMatching = accentToken == aToken && gradientToken == gToken && wallpaperToken == wToken && surfaceToken == sToken

                    FilterChip(
                        selected = isMatching,
                        onClick = {
                            accentToken = aToken
                            gradientToken = gToken
                            wallpaperToken = wToken
                            surfaceToken = sToken
                            applyLive()
                        },
                        leadingIcon = {
                            Box(
                                modifier = Modifier
                                    .size(16.dp)
                                    .clip(CircleShape)
                                    .background(Brush.linearGradient(listOf(c1, c2Preset))),
                            )
                        },
                        label = { Text(preset.title) },
                    )
                }
            }

            // Material 3 Semantic Roles
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 2.dp),
                ) {
                    Text(
                        text = "Material 3 · Системные роли",
                        style = MaterialTheme.typography.titleSmallEmphasized,
                        color = scheme.onSurface,
                    )
                    Text(
                        text = if (MonetUtils.isM3SemanticSupported()) " · Android 14+" else " · Fallback",
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant,
                    )
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    semanticAccentRoles.forEach { role ->
                        val token = if (dark) role.darkToken else role.lightToken
                        val argb = MonetUtils.getColor(token)
                        if (argb != 0) {
                            MonetSwatchTile(
                                toneLabel = role.label,
                                swatchColor = Color(argb),
                                selected = token == activeToken,
                                onClick = {
                                    when (selectedTarget) {
                                        TARGET_ACCENT -> accentToken = token
                                        TARGET_GRADIENT -> gradientToken = if (gradientToken == token) null else token
                                        TARGET_WALLPAPER -> wallpaperToken = if (wallpaperToken == token) null else token
                                        TARGET_SURFACE -> surfaceToken = if (surfaceToken == token) null else token
                                    }
                                    applyLive()
                                },
                            )
                        }
                    }
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    val effectiveSurfaceRoles = remember(dark) {
                        if (dark) {
                            semanticSurfaceRoles + listOf(
                                SemanticRoleMeta("A1", "m3_amoled_card", "m3_amoled_card"),
                                SemanticRoleMeta("A2", "m3_amoled_block", "m3_amoled_block"),
                            )
                        } else {
                            semanticSurfaceRoles
                        }
                    }
                    effectiveSurfaceRoles.forEach { role ->
                        val token = if (dark) role.darkToken else role.lightToken
                        val argb = MonetUtils.getColor(token)
                        if (argb != 0) {
                            MonetSwatchTile(
                                toneLabel = role.label,
                                swatchColor = Color(argb),
                                selected = token == activeToken,
                                onClick = {
                                    when (selectedTarget) {
                                        TARGET_ACCENT -> accentToken = token
                                        TARGET_GRADIENT -> gradientToken = if (gradientToken == token) null else token
                                        TARGET_WALLPAPER -> wallpaperToken = if (wallpaperToken == token) null else token
                                        TARGET_SURFACE -> surfaceToken = if (surfaceToken == token) null else token
                                    }
                                    applyLive()
                                },
                            )
                        }
                    }
                }
            }

            // Monet Families (a1-n2 + e on API 35+)
            families.forEach { family ->
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 2.dp),
                    ) {
                        Text(
                            text = family.title,
                            style = MaterialTheme.typography.titleSmallEmphasized,
                            color = scheme.onSurface,
                        )
                        Text(
                            text = " · ${family.subtitle}",
                            style = MaterialTheme.typography.bodySmall,
                            color = scheme.onSurfaceVariant,
                        )
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        MonetUtils.MONET_TONES.forEach { tone ->
                            val token = "${family.prefix}_$tone"
                            val argb = MonetUtils.getColor(token)
                            if (argb != 0) {
                                MonetSwatchTile(
                                    toneLabel = tone.toString(),
                                    swatchColor = Color(argb),
                                    selected = token == activeToken,
                                    onClick = {
                                        when (selectedTarget) {
                                            TARGET_ACCENT -> accentToken = token
                                            TARGET_GRADIENT -> gradientToken = if (gradientToken == token) null else token
                                            TARGET_WALLPAPER -> wallpaperToken = if (wallpaperToken == token) null else token
                                            TARGET_SURFACE -> surfaceToken = if (surfaceToken == token) null else token
                                        }
                                        applyLive()
                                    },
                                )
                            }
                        }
                    }
                }
            }

            // Bottom Actions
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                FilledTonalButton(
                    onClick = {
                        MonetAccentHelper.clearCustomMonetAccent(themeInfo, isNight, false)
                        Theme.switchThemeWithReveal(themeInfo, isNight, MonetAccentHelper.MONET_PRIMARY_THEME_ACCENT_ID, null)
                        NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.themeAccentListUpdated)
                        if (!fragment.isFinished && fragment.fragmentView != null && fragment.parentActivity != null) {
                            BulletinFactory.of(fragment)
                                .createSimpleBulletin(R.raw.info, "Сброшено к системному акценту Monet")
                                .show()
                        }
                        dismiss()
                    },
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp),
                ) {
                    Text("Сбросить")
                }
                Button(
                    onClick = { dismiss() },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = accentColor,
                        contentColor = onAccent,
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp),
                ) {
                    Text("Готово")
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun MonetSwatchTile(
    toneLabel: String,
    swatchColor: Color,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val morph = remember { Morph(MaterialShapes.Square, MaterialShapes.Cookie9Sided) }
    val progress by animateFloatAsState(
        targetValue = if (selected) 1f else 0f,
        animationSpec = MaterialTheme.motionScheme.fastSpatialSpec(),
        label = "swatchMorph",
    )
    val shape = MorphPolygonShape(morph, progress)
    val inkColor = remember(swatchColor) { ExteraThemeBridge.contrastOnColor(swatchColor) }
    val unselectedBorder = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)
    val borderColor by animateColorAsState(
        targetValue = if (selected) inkColor else unselectedBorder,
        animationSpec = MaterialTheme.motionScheme.fastEffectsSpec(),
        label = "swatchBorder",
    )

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(48.dp)
            .clip(shape)
            .background(swatchColor)
            .border(width = if (selected) 2.2.dp else 1.dp, color = borderColor, shape = shape)
            .clickable(onClick = onClick),
    ) {
        Text(
            text = toneLabel,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
            color = inkColor,
        )
    }
}
