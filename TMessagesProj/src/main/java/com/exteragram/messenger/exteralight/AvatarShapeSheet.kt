/*

 This is the source code of exteraLight for Android.

 Licensed under the GNU GPL v. 3 or later.

*/

package com.exteragram.messenger.exteralight

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import com.exteragram.messenger.exteralight.compose.ExteraIcons
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.graphics.shapes.Morph
import com.exteragram.messenger.exteralight.compose.ExteraComposeBottomSheet
import com.exteragram.messenger.exteralight.compose.ExteraMaterialShapes
import com.exteragram.messenger.exteralight.compose.ExteraStatusPill
import com.exteragram.messenger.exteralight.compose.LocalExteraSafeInsets
import com.exteragram.messenger.exteralight.compose.MorphPolygonShape
import com.exteragram.messenger.exteralight.compose.RoundedPolygonShape
import org.telegram.messenger.UserConfig
import org.telegram.messenger.UserObject
import org.telegram.ui.ActionBar.BaseFragment
import org.telegram.ui.Components.AvatarDrawable
import org.telegram.ui.Components.BackupImageView

class AvatarShapeSheet(
    private val fragment: BaseFragment,
) : ExteraComposeBottomSheet(fragment, needFocus = false) {

    private data class ShapeOption(
        val mode: Int,
        val title: String,
    )

    private data class ShapeSection(
        val header: String,
        val items: List<ShapeOption>,
    )

    private val sections = listOf(
        ShapeSection(
            "Базовые",
            listOf(
                ShapeOption(ExteraLightStyleConfig.AVATAR_SHAPE_DEFAULT, ExteraLightStyleConfig.avatarShapeLabel(ExteraLightStyleConfig.AVATAR_SHAPE_DEFAULT)),
                ShapeOption(ExteraLightStyleConfig.AVATAR_SHAPE_SQUIRCLE, ExteraLightStyleConfig.avatarShapeLabel(ExteraLightStyleConfig.AVATAR_SHAPE_SQUIRCLE)),
                ShapeOption(ExteraLightStyleConfig.AVATAR_SHAPE_SLANTED_SQUARE, ExteraLightStyleConfig.avatarShapeLabel(ExteraLightStyleConfig.AVATAR_SHAPE_SLANTED_SQUARE)),
                ShapeOption(ExteraLightStyleConfig.AVATAR_SHAPE_ARCH, ExteraLightStyleConfig.avatarShapeLabel(ExteraLightStyleConfig.AVATAR_SHAPE_ARCH)),
                ShapeOption(ExteraLightStyleConfig.AVATAR_SHAPE_PENTAGON, ExteraLightStyleConfig.avatarShapeLabel(ExteraLightStyleConfig.AVATAR_SHAPE_PENTAGON)),
                ShapeOption(ExteraLightStyleConfig.AVATAR_SHAPE_DIAMOND, ExteraLightStyleConfig.avatarShapeLabel(ExteraLightStyleConfig.AVATAR_SHAPE_DIAMOND)),
                ShapeOption(ExteraLightStyleConfig.AVATAR_SHAPE_GEM, ExteraLightStyleConfig.avatarShapeLabel(ExteraLightStyleConfig.AVATAR_SHAPE_GEM)),
            ),
        ),
        ShapeSection(
            "Печенья и солнце",
            listOf(
                ShapeOption(ExteraLightStyleConfig.AVATAR_SHAPE_COOKIE_4, ExteraLightStyleConfig.avatarShapeLabel(ExteraLightStyleConfig.AVATAR_SHAPE_COOKIE_4)),
                ShapeOption(ExteraLightStyleConfig.AVATAR_SHAPE_COOKIE_6, ExteraLightStyleConfig.avatarShapeLabel(ExteraLightStyleConfig.AVATAR_SHAPE_COOKIE_6)),
                ShapeOption(ExteraLightStyleConfig.AVATAR_SHAPE_COOKIE_7, ExteraLightStyleConfig.avatarShapeLabel(ExteraLightStyleConfig.AVATAR_SHAPE_COOKIE_7)),
                ShapeOption(ExteraLightStyleConfig.AVATAR_SHAPE_COOKIE, ExteraLightStyleConfig.avatarShapeLabel(ExteraLightStyleConfig.AVATAR_SHAPE_COOKIE)),
                ShapeOption(ExteraLightStyleConfig.AVATAR_SHAPE_COOKIE_12, ExteraLightStyleConfig.avatarShapeLabel(ExteraLightStyleConfig.AVATAR_SHAPE_COOKIE_12)),
                ShapeOption(ExteraLightStyleConfig.AVATAR_SHAPE_SUNNY, ExteraLightStyleConfig.avatarShapeLabel(ExteraLightStyleConfig.AVATAR_SHAPE_SUNNY)),
                ShapeOption(ExteraLightStyleConfig.AVATAR_SHAPE_VERY_SUNNY, ExteraLightStyleConfig.avatarShapeLabel(ExteraLightStyleConfig.AVATAR_SHAPE_VERY_SUNNY)),
                ShapeOption(ExteraLightStyleConfig.AVATAR_SHAPE_BURST, ExteraLightStyleConfig.avatarShapeLabel(ExteraLightStyleConfig.AVATAR_SHAPE_BURST)),
            ),
        ),
        ShapeSection(
            "Органические",
            listOf(
                ShapeOption(ExteraLightStyleConfig.AVATAR_SHAPE_CLOVER, ExteraLightStyleConfig.avatarShapeLabel(ExteraLightStyleConfig.AVATAR_SHAPE_CLOVER)),
                ShapeOption(ExteraLightStyleConfig.AVATAR_SHAPE_CLOVER_8, ExteraLightStyleConfig.avatarShapeLabel(ExteraLightStyleConfig.AVATAR_SHAPE_CLOVER_8)),
                ShapeOption(ExteraLightStyleConfig.AVATAR_SHAPE_FLOWER, ExteraLightStyleConfig.avatarShapeLabel(ExteraLightStyleConfig.AVATAR_SHAPE_FLOWER)),
                ShapeOption(ExteraLightStyleConfig.AVATAR_SHAPE_PUFFY_DIAMOND, ExteraLightStyleConfig.avatarShapeLabel(ExteraLightStyleConfig.AVATAR_SHAPE_PUFFY_DIAMOND)),
                ShapeOption(ExteraLightStyleConfig.AVATAR_SHAPE_PIXEL_CIRCLE, ExteraLightStyleConfig.avatarShapeLabel(ExteraLightStyleConfig.AVATAR_SHAPE_PIXEL_CIRCLE)),
                ShapeOption(ExteraLightStyleConfig.AVATAR_SHAPE_GHOSTISH, ExteraLightStyleConfig.avatarShapeLabel(ExteraLightStyleConfig.AVATAR_SHAPE_GHOSTISH)),
                ShapeOption(ExteraLightStyleConfig.AVATAR_SHAPE_HEART, ExteraLightStyleConfig.avatarShapeLabel(ExteraLightStyleConfig.AVATAR_SHAPE_HEART)),
            ),
        ),
    )

    private val initialMode: Int = ExteraLightStyleConfig.avatarShapeMode
    private var selectedModeState by mutableIntStateOf(initialMode)
    private var rebuilt = false

    override fun onStop() {
        if (!rebuilt && selectedModeState != initialMode) {
            rebuilt = true
            fragment.parentLayout?.rebuildFragments(0)
        }
        super.onStop()
    }

    @OptIn(ExperimentalMaterial3ExpressiveApi::class)
    @Composable
    override fun SheetContent() {
        val scheme = MaterialTheme.colorScheme
        val bottomInset = LocalExteraSafeInsets.current.bottom

        val user = remember { UserConfig.getInstance(UserConfig.selectedAccount).getCurrentUser() }
        val displayName = remember(user) {
            if (user != null) UserObject.getUserName(user).ifBlank { "exteraLight" } else "exteraLight"
        }

        var prevMode by remember { mutableIntStateOf(selectedModeState) }
        var targetMode by remember { mutableIntStateOf(selectedModeState) }
        var morphTarget by remember { mutableIntStateOf(1) }

        LaunchedEffect(selectedModeState) {
            if (targetMode != selectedModeState) {
                prevMode = targetMode
                targetMode = selectedModeState
                morphTarget++
            }
        }

        val morph = remember(prevMode, targetMode) {
            Morph(
                ExteraMaterialShapes.fromAvatarMode(prevMode),
                ExteraMaterialShapes.fromAvatarMode(targetMode),
            )
        }
        val morphProgress by animateFloatAsState(
            targetValue = morphTarget.toFloat(),
            animationSpec = MaterialTheme.motionScheme.defaultSpatialSpec(),
            label = "avatarMorph",
        )
        val localFrac = (morphProgress - (morphTarget - 1)).coerceIn(0f, 1f)
        val previewShape = MorphPolygonShape(morph, localFrac)

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 28.dp + bottomInset),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // Drag handle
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
                modifier = Modifier.fillMaxWidth(),
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedPolygonShape(MaterialShapes.Cookie9Sided))
                        .background(scheme.primaryContainer),
                ) {
                    Icon(
                        imageVector = ExteraIcons.Palette,
                        contentDescription = null,
                        tint = scheme.onPrimaryContainer,
                        modifier = Modifier.size(22.dp),
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Форма аватарок",
                        style = MaterialTheme.typography.titleMediumEmphasized,
                        color = scheme.onSurface,
                    )
                    Text(
                        text = "Material 3 Expressive · Контур в чатах и профиле",
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant,
                    )
                }
            }

            // Live Morph Preview Card
            Surface(
                shape = MaterialTheme.shapes.extraLarge,
                color = scheme.primaryContainer.copy(alpha = 0.24f),
                border = BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.55f)),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    modifier = Modifier.padding(16.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(74.dp)
                            .clip(previewShape)
                            .border(2.dp, scheme.primary.copy(alpha = 0.55f), previewShape),
                    ) {
                        AndroidView(
                            factory = { ctx ->
                                BackupImageView(ctx).apply {
                                    setRoundRadius(0)
                                    imageReceiver.setAllowAvatarShape(false)
                                    val avatarDrawable = AvatarDrawable().apply {
                                        if (user != null) {
                                            setInfo(user)
                                        } else {
                                            setInfo(0L, displayName, null)
                                        }
                                    }
                                    if (user != null) {
                                        setForUserOrChat(user, avatarDrawable)
                                    } else {
                                        setImageDrawable(avatarDrawable)
                                    }
                                }
                            },
                            modifier = Modifier.fillMaxSize(),
                        )
                    }

                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = displayName,
                                style = MaterialTheme.typography.titleMediumEmphasized,
                                color = scheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            ExteraStatusPill(
                                text = ExteraLightStyleConfig.avatarShapeLabel(selectedModeState),
                                containerColor = scheme.secondaryContainer,
                                contentColor = scheme.onSecondaryContainer,
                            )
                        }
                        Text(
                            text = "Анимированный предпросмотр выбранной формы",
                            style = MaterialTheme.typography.bodySmall,
                            color = scheme.onSurfaceVariant,
                        )
                    }
                }
            }

            // Adaptive grid of all 22 MaterialShapes
            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                val cols = if (maxWidth >= 480.dp) 4 else 3
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    sections.forEach { section ->
                        Text(
                            text = section.header,
                            style = MaterialTheme.typography.titleSmallEmphasized,
                            color = scheme.primary,
                            modifier = Modifier.padding(horizontal = 4.dp),
                        )
                        val rows = section.items.chunked(cols)
                        rows.forEach { rowItems ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                rowItems.forEach { opt ->
                                    ShapeOptionCard(
                                        title = opt.title,
                                        mode = opt.mode,
                                        selected = opt.mode == selectedModeState,
                                        onClick = {
                                            selectedModeState = opt.mode
                                            ExteraLightStyleConfig.avatarShapeMode = opt.mode
                                        },
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                                repeat(cols - rowItems.size) {
                                    Spacer(modifier = Modifier.weight(1f))
                                }
                            }
                        }
                    }
                }
            }

            // Bottom Actions
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                FilledTonalButton(
                    onClick = {
                        selectedModeState = ExteraLightStyleConfig.AVATAR_SHAPE_DEFAULT
                        ExteraLightStyleConfig.avatarShapeMode = ExteraLightStyleConfig.AVATAR_SHAPE_DEFAULT
                    },
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp),
                ) {
                    Text("Сбросить")
                }
                Button(
                    onClick = { dismiss() },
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
private fun ShapeOptionCard(
    title: String,
    mode: Int,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val containerColor by animateColorAsState(
        targetValue = if (selected) scheme.secondaryContainer else scheme.surfaceContainerLowest,
        animationSpec = MaterialTheme.motionScheme.fastEffectsSpec(),
        label = "shapeCardBg",
    )
    val shape = RoundedPolygonShape(ExteraMaterialShapes.fromAvatarMode(mode))
    val cornerRadius = if (selected) 16.dp else 20.dp

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(cornerRadius),
        color = containerColor,
        border = BorderStroke(
            width = if (selected) 1.6.dp else 1.dp,
            color = if (selected) scheme.primary else scheme.outlineVariant.copy(alpha = 0.55f),
        ),
        modifier = modifier,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 12.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(shape)
                    .background(
                        if (selected) scheme.primary else scheme.onSurfaceVariant.copy(alpha = 0.16f),
                    )
                    .border(
                        width = 1.4.dp,
                        color = if (selected) scheme.primary else scheme.onSurfaceVariant.copy(alpha = 0.30f),
                        shape = shape,
                    ),
            )
            Text(
                text = title,
                style = MaterialTheme.typography.labelMedium,
                color = if (selected) scheme.onSecondaryContainer else scheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
            )
        }
    }
}
