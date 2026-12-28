/*

 This is the source code of exteraGram for Android.

 We do not and cannot prevent the use of our code,
 but be respectful and credit the original author.

 Copyright @exteraGram, 2022-2026

 Licensed under the GNU GPL v. 3 or later, with the additional terms
 in ADDITIONAL_TERMS.md at the root of the repository.

*/

package com.exteragram.messenger.exterabox

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import com.exteragram.messenger.exteralight.compose.ExteraIcons
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.exteragram.messenger.exteralight.compose.ExteraComposeBottomSheet
import com.exteragram.messenger.exteralight.compose.ExteraSegmentedSection
import com.exteragram.messenger.exteralight.compose.ExteraSegmentedSwitchRow
import com.exteragram.messenger.exteralight.compose.LocalExteraSafeInsets
import com.exteragram.messenger.exteralight.compose.RoundedPolygonShape
import org.telegram.messenger.LocaleController.getString
import org.telegram.messenger.R
import org.telegram.ui.ActionBar.BaseFragment
import org.telegram.ui.ActionBar.Theme
import org.telegram.ui.Components.BulletinFactory
import java.lang.ref.WeakReference
import java.util.UUID

internal fun BaseFragment.isAliveForUi(): Boolean =
    !isFinished && fragmentView != null && parentActivity != null && parentLayout != null

object ExteraBoxSpoofDialogs {

    fun showGlobalSpoofDialog(
        fragment: BaseFragment,
        controller: ExteraBoxController,
        @Suppress("UNUSED_PARAMETER") rp: Theme.ResourcesProvider? = null,
    ) {
        if (fragment.parentActivity == null) return
        val snapshot = controller.getStateSnapshot()

        fragment.showDialog(object : ExteraComposeBottomSheet(fragment, needFocus = true) {
            @OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalLayoutApi::class)
            @Composable
            override fun SheetContent() {
                var hwidEnabled by remember { mutableStateOf(snapshot.defaultHwidEnabled) }
                var selectedPreset by remember { mutableStateOf(ClientSpoofPreset.fromId(snapshot.defaultClientPreset)) }
                var hwidText by remember { mutableStateOf((snapshot.deviceHwid as String?).orEmpty()) }
                var customUaText by remember { mutableStateOf((snapshot.defaultCustomUserAgent as String?).orEmpty()) }

                val scheme = MaterialTheme.colorScheme
                val bottomInset = LocalExteraSafeInsets.current.bottom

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

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(44.dp)
                                .clip(RoundedPolygonShape(MaterialShapes.Cookie9Sided))
                                .background(scheme.primaryContainer),
                        ) {
                            Icon(
                                imageVector = ExteraIcons.Devices,
                                contentDescription = null,
                                tint = scheme.onPrimaryContainer,
                                modifier = Modifier.size(22.dp),
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "HWID и подмена клиента",
                                style = MaterialTheme.typography.titleMediumEmphasized,
                                color = scheme.onSurface,
                            )
                            Text(
                                text = "Глобальные заголовки User-Agent и устройства",
                                style = MaterialTheme.typography.bodySmall,
                                color = scheme.onSurfaceVariant,
                            )
                        }
                    }

                    ExteraSegmentedSection {
                        ExteraSegmentedSwitchRow(
                            title = "Отправлять HWID подписке",
                            subtitle = "Отправляет подписке информацию о телефоне, версии ОС и модели",
                            icon = ExteraIcons.Security,
                            checked = hwidEnabled,
                            onCheckedChange = { hwidEnabled = it },
                            index = 0,
                            count = 1,
                        )
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "Клиент (User-Agent)",
                            style = MaterialTheme.typography.titleSmallEmphasized,
                            color = scheme.primary,
                            modifier = Modifier.padding(horizontal = 4.dp),
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            ClientSpoofPreset.entries.forEach { preset ->
                                val selected = preset == selectedPreset
                                FilterChip(
                                    selected = selected,
                                    onClick = { selectedPreset = preset },
                                    leadingIcon = if (selected) {
                                        {
                                            Icon(
                                                imageVector = ExteraIcons.Check,
                                                contentDescription = null,
                                                modifier = Modifier.size(16.dp),
                                            )
                                        }
                                    } else null,
                                    label = { Text(preset.displayName) },
                                )
                            }
                        }
                    }

                    AnimatedVisibility(visible = selectedPreset == ClientSpoofPreset.CUSTOM) {
                        OutlinedTextField(
                            value = customUaText,
                            onValueChange = { customUaText = it },
                            label = { Text("User-Agent") },
                            placeholder = { Text("Happ/3.0.0/android") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }

                    OutlinedTextField(
                        value = hwidText,
                        onValueChange = { hwidText = it },
                        label = { Text("HWID устройства") },
                        singleLine = true,
                        trailingIcon = {
                            IconButton(
                                onClick = {
                                    hwidText = UUID.randomUUID().toString().replace("-", "").take(16)
                                    if (fragment.isAliveForUi()) {
                                        BulletinFactory.of(fragment)
                                            .createSimpleBulletin(R.drawable.msg_copy, "Сгенерирован новый HWID (нажмите «Сохранить»)")
                                            .show()
                                    }
                                },
                            ) {
                                Icon(ExteraIcons.Refresh, contentDescription = "Новый HWID")
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        TextButton(
                            onClick = { dismiss() },
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp),
                        ) {
                            Text(getString(R.string.Cancel))
                        }
                        Button(
                            onClick = {
                                controller.setGlobalSpoofSettings(
                                    hwidEnabled = hwidEnabled,
                                    deviceHwid = hwidText,
                                    presetId = selectedPreset.id,
                                    customUserAgent = customUaText,
                                )
                                dismiss()
                                if (fragment.isAliveForUi()) {
                                    BulletinFactory.of(fragment).createSuccessBulletin("Настройки HWID сохранены").show()
                                }
                            },
                            modifier = Modifier
                                .weight(1.3f)
                                .height(48.dp),
                        ) {
                            Text(getString(R.string.Save))
                        }
                    }
                }
            }
        })
    }

    fun showSubscriptionSpoofDialog(
        fragment: BaseFragment,
        controller: ExteraBoxController,
        sub: SubscriptionItem,
        @Suppress("UNUSED_PARAMETER") rp: Theme.ResourcesProvider? = null,
    ) {
        if (fragment.parentActivity == null) return
        val snapshot = controller.getStateSnapshot()
        val globalPreset = ClientSpoofPreset.fromId(snapshot.defaultClientPreset)

        fragment.showDialog(object : ExteraComposeBottomSheet(fragment, needFocus = true) {
            @OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalLayoutApi::class)
            @Composable
            override fun SheetContent() {
                var hwidEnabled by remember { mutableStateOf(sub.hwidEnabled) }
                var selectedPresetId by remember { mutableStateOf((sub.clientPreset as String?).orEmpty()) }
                var hwidText by remember { mutableStateOf((sub.customHwid as String?).orEmpty()) }
                var customUaText by remember { mutableStateOf((sub.customUserAgent as String?).orEmpty()) }

                val scheme = MaterialTheme.colorScheme
                val bottomInset = LocalExteraSafeInsets.current.bottom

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

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(44.dp)
                                .clip(RoundedPolygonShape(MaterialShapes.Cookie9Sided))
                                .background(scheme.primaryContainer),
                        ) {
                            Icon(
                                imageVector = ExteraIcons.Devices,
                                contentDescription = null,
                                tint = scheme.onPrimaryContainer,
                                modifier = Modifier.size(22.dp),
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "HWID и клиент: ${sub.name}",
                                style = MaterialTheme.typography.titleMediumEmphasized,
                                color = scheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = "Переопределение для конкретной подписки",
                                style = MaterialTheme.typography.bodySmall,
                                color = scheme.onSurfaceVariant,
                            )
                        }
                    }

                    ExteraSegmentedSection {
                        ExteraSegmentedSwitchRow(
                            title = "Отправлять HWID для этой подписки",
                            icon = ExteraIcons.Security,
                            checked = hwidEnabled,
                            onCheckedChange = { hwidEnabled = it },
                            index = 0,
                            count = 1,
                        )
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "Клиент (User-Agent)",
                            style = MaterialTheme.typography.titleSmallEmphasized,
                            color = scheme.primary,
                            modifier = Modifier.padding(horizontal = 4.dp),
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            val defaultSelected = selectedPresetId.isBlank()
                            FilterChip(
                                selected = defaultSelected,
                                onClick = { selectedPresetId = "" },
                                leadingIcon = if (defaultSelected) {
                                    {
                                        Icon(
                                            imageVector = ExteraIcons.Check,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp),
                                        )
                                    }
                                } else null,
                                label = { Text("По умолчанию (${globalPreset.displayName})") },
                            )
                            ClientSpoofPreset.entries.forEach { preset ->
                                val selected = selectedPresetId == preset.id
                                FilterChip(
                                    selected = selected,
                                    onClick = { selectedPresetId = preset.id },
                                    leadingIcon = if (selected) {
                                        {
                                            Icon(
                                                imageVector = ExteraIcons.Check,
                                                contentDescription = null,
                                                modifier = Modifier.size(16.dp),
                                            )
                                        }
                                    } else null,
                                    label = { Text(preset.displayName) },
                                )
                            }
                        }
                    }

                    AnimatedVisibility(visible = selectedPresetId == ClientSpoofPreset.CUSTOM.id) {
                        OutlinedTextField(
                            value = customUaText,
                            onValueChange = { customUaText = it },
                            label = { Text("User-Agent") },
                            placeholder = { Text("Happ/3.0.0/android") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }

                    OutlinedTextField(
                        value = hwidText,
                        onValueChange = { hwidText = it },
                        label = { Text("Свой HWID") },
                        placeholder = { Text("По умолчанию: ${controller.getEffectiveHwid(null)}") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        FilledTonalButton(
                            onClick = { dismiss() },
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                            modifier = Modifier
                                .weight(0.9f)
                                .heightIn(min = 48.dp),
                        ) {
                            Text(
                                text = getString(R.string.Cancel),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Button(
                            onClick = {
                                controller.updateSubscriptionSpoofSettings(
                                    subId = sub.id,
                                    hwidEnabled = hwidEnabled,
                                    clientPreset = selectedPresetId,
                                    customUserAgent = customUaText,
                                    customHwid = hwidText,
                                )
                                dismiss()
                                if (fragment.isAliveForUi()) {
                                    BulletinFactory.of(fragment)
                                        .createSimpleBulletin(R.drawable.msg_download, "Обновляю подписку...")
                                        .show()
                                }
                                val weakFrag = WeakReference(fragment)
                                controller.refreshSubscription(sub.id) { count, err ->
                                    val frag = weakFrag.get() ?: return@refreshSubscription
                                    if (!frag.isAliveForUi()) return@refreshSubscription
                                    if (err != null) {
                                        BulletinFactory.of(frag).createErrorBulletin(err).show()
                                    } else {
                                        BulletinFactory.of(frag).createSuccessBulletin("Обновлено: $count").show()
                                    }
                                }
                            },
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                            modifier = Modifier
                                .weight(1.4f)
                                .heightIn(min = 48.dp),
                        ) {
                            Text(
                                text = "Сохранить и обновить",
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        })
    }
}
