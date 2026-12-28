/*

 This is the source code of exteraLight for Android.

 Licensed under the GNU GPL v. 3 or later.

*/

package com.exteragram.messenger.ayulight

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import com.exteragram.messenger.exteralight.compose.ExteraIcons
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.exteragram.messenger.exteralight.compose.ExteraComposeBottomSheet
import com.exteragram.messenger.exteralight.compose.ExteraMetricTextStyles
import com.exteragram.messenger.exteralight.compose.ExteraStatusColors
import com.exteragram.messenger.exteralight.compose.LocalExteraSafeInsets
import com.exteragram.messenger.exteralight.compose.RoundedPolygonShape
import com.exteragram.messenger.exteralight.compose.exteraStatus
import org.telegram.messenger.AndroidUtilities
import org.telegram.messenger.LocaleController
import org.telegram.messenger.MessageObject
import org.telegram.messenger.R
import org.telegram.messenger.Utilities
import org.telegram.ui.ActionBar.BaseFragment
import org.telegram.ui.Components.BulletinFactory
import java.lang.ref.WeakReference

object AyuEditHistorySheet {

    private const val MAX_DIFF_TOKENS = 240

    private data class RevItem(
        val header: String,
        val text: String,
        val mediaInfo: String?,
        val isCurrent: Boolean,
    )

    @JvmStatic
    fun show(fragment: BaseFragment?, account: Int, messageObject: MessageObject?) {
        if (fragment == null || fragment.parentActivity == null || messageObject == null) return

        val dialogId = messageObject.getDialogId()
        val mid = messageObject.getId()
        val weakFrag = WeakReference(fragment)

        Utilities.globalQueue.postRunnable {
            val entries = AyuLightDatabase.getInstance(account).getEditHistorySync(dialogId, mid)
            AndroidUtilities.runOnUIThread {
                val frag = weakFrag.get() ?: return@runOnUIThread
                if (frag.isFinished || frag.fragmentView == null || frag.parentLayout == null || frag.parentActivity == null) {
                    return@runOnUIThread
                }

                if (entries.isEmpty()) {
                    BulletinFactory.of(frag).createSimpleBulletin(R.raw.info, "История изменений пуста").show()
                    return@runOnUIThread
                }

                val currentText = messageObject.messageOwner?.message ?: ""
                val currentMediaInfo = AyuLightDatabase.describeMedia(messageObject.messageOwner?.media)
                val hasCurrent = currentText.isNotEmpty() || currentMediaInfo != null

                val revisions = ArrayList<RevItem>(entries.size + 1)
                if (hasCurrent) {
                    revisions.add(RevItem("Текущая версия", currentText, currentMediaInfo, true))
                }
                for (entry in entries) {
                    val dateStr = LocaleController.formatDateTime(entry.editDate.toLong(), true)
                    revisions.add(RevItem("Версия от $dateStr", entry.text, entry.mediaInfo, false))
                }

                frag.showDialog(object : ExteraComposeBottomSheet(frag, needFocus = false) {
                    @OptIn(ExperimentalMaterial3ExpressiveApi::class)
                    @Composable
                    override fun SheetContent() {
                        var diffEnabled by remember { mutableStateOf(true) }
                        val scheme = MaterialTheme.colorScheme
                        val status = MaterialTheme.exteraStatus
                        val bottomInset = LocalExteraSafeInsets.current.bottom

                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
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
                                        imageVector = ExteraIcons.History,
                                        contentDescription = null,
                                        tint = scheme.onPrimaryContainer,
                                        modifier = Modifier.size(22.dp),
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "История изменений (${entries.size})",
                                        style = MaterialTheme.typography.titleMediumEmphasized,
                                        color = scheme.onSurface,
                                    )
                                    Text(
                                        text = "Нажмите на версию, чтобы скопировать текст",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = scheme.onSurfaceVariant,
                                    )
                                }
                            }

                            if (revisions.size > 1) {
                                FilterChip(
                                    selected = diffEnabled,
                                    onClick = { diffEnabled = !diffEnabled },
                                    leadingIcon = if (diffEnabled) {
                                        { Icon(ExteraIcons.Check, contentDescription = null, modifier = Modifier.size(16.dp)) }
                                    } else null,
                                    label = {
                                        Text(if (diffEnabled) "Подсветка diff: Вкл" else "Подсветка diff: Выкл")
                                    },
                                )
                            }

                            LazyColumn(
                                verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(max = 420.dp),
                            ) {
                                itemsIndexed(revisions) { idx, rev ->
                                    val prevText = if (diffEnabled && idx + 1 < revisions.size) revisions[idx + 1].text else null
                                    val renderedBody = remember(rev.text, prevText, status) {
                                        if (prevText != null) {
                                            buildWordDiffAnnotated(prevText, rev.text, status)
                                        } else {
                                            AnnotatedString(rev.text.ifEmpty { "(пусто)" })
                                        }
                                    }

                                    SegmentedListItem(
                                        onClick = {
                                            if (rev.text.isNotEmpty()) {
                                                AndroidUtilities.addToClipboard(rev.text)
                                                if (!frag.isFinished && frag.fragmentView != null && frag.parentActivity != null) {
                                                    BulletinFactory.of(frag)
                                                        .createCopyBulletin(LocaleController.getString(R.string.TextCopied))
                                                        .show()
                                                }
                                            }
                                        },
                                        shapes = ListItemDefaults.segmentedShapes(index = idx, count = revisions.size),
                                        colors = ListItemDefaults.segmentedColors(
                                            containerColor = if (rev.isCurrent) {
                                                scheme.secondaryContainer.copy(alpha = 0.55f)
                                            } else {
                                                scheme.surfaceContainerHigh
                                            },
                                        ),
                                        overlineContent = {
                                            Text(
                                                text = rev.header,
                                                style = ExteraMetricTextStyles.metricLabel,
                                                color = if (rev.isCurrent) scheme.onSecondaryContainer else scheme.onSurfaceVariant,
                                            )
                                        },
                                        supportingContent = if (!rev.mediaInfo.isNullOrEmpty()) {
                                            {
                                                Text(
                                                    text = rev.mediaInfo,
                                                    style = MaterialTheme.typography.labelMedium,
                                                    color = scheme.primary,
                                                )
                                            }
                                        } else null,
                                        trailingContent = if (rev.text.isNotEmpty()) {
                                            {
                                                Icon(
                                                    imageVector = ExteraIcons.ContentCopy,
                                                    contentDescription = "Копировать",
                                                    tint = scheme.onSurfaceVariant,
                                                    modifier = Modifier.size(18.dp),
                                                )
                                            }
                                        } else null,
                                        modifier = Modifier.fillMaxWidth(),
                                    ) {
                                        Text(
                                            text = renderedBody,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = scheme.onSurface,
                                        )
                                    }
                                }
                            }

                            Button(
                                onClick = { dismiss() },
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(LocaleController.getString(R.string.Close))
                            }
                        }
                    }
                })
            }
        }
    }

    private fun buildWordDiffAnnotated(
        oldText: String,
        newText: String,
        status: ExteraStatusColors,
    ): AnnotatedString {
        if (oldText == newText) return AnnotatedString(newText.ifEmpty { "(пусто)" })
        val oldTokens = tokenize(oldText)
        val newTokens = tokenize(newText)
        if (oldTokens.size > MAX_DIFF_TOKENS || newTokens.size > MAX_DIFF_TOKENS) {
            return AnnotatedString(newText.ifEmpty { "(пусто)" })
        }

        val m = oldTokens.size
        val n = newTokens.size
        val dp = Array(m + 1) { IntArray(n + 1) }
        for (i in m - 1 downTo 0) {
            val oi = oldTokens[i]
            val row = dp[i]
            val nextRow = dp[i + 1]
            for (j in n - 1 downTo 0) {
                row[j] = if (oi == newTokens[j]) {
                    nextRow[j + 1] + 1
                } else {
                    maxOf(nextRow[j], row[j + 1])
                }
            }
        }

        val addStyle = SpanStyle(
            color = status.onGoodContainer,
            background = status.goodContainer.copy(alpha = 0.72f),
            fontWeight = FontWeight.Medium,
        )
        val delStyle = SpanStyle(
            color = status.onBadContainer,
            background = status.badContainer.copy(alpha = 0.65f),
            textDecoration = TextDecoration.LineThrough,
        )

        val annotated = buildAnnotatedString {
            var i = 0
            var j = 0
            while (i < m && j < n) {
                if (oldTokens[i] == newTokens[j]) {
                    append(newTokens[j])
                    i++
                    j++
                } else if (dp[i + 1][j] >= dp[i][j + 1]) {
                    val tok = oldTokens[i]
                    if (tok.isNotBlank()) withStyle(delStyle) { append(tok) } else append(tok)
                    i++
                } else {
                    val tok = newTokens[j]
                    if (tok.isNotBlank()) withStyle(addStyle) { append(tok) } else append(tok)
                    j++
                }
            }
            while (i < m) {
                val tok = oldTokens[i++]
                if (tok.isNotBlank()) withStyle(delStyle) { append(tok) } else append(tok)
            }
            while (j < n) {
                val tok = newTokens[j++]
                if (tok.isNotBlank()) withStyle(addStyle) { append(tok) } else append(tok)
            }
        }
        return if (annotated.isEmpty()) AnnotatedString("(пусто)") else annotated
    }

    private fun tokenize(input: String): List<String> {
        if (input.isEmpty()) return emptyList()
        val result = ArrayList<String>()
        var start = 0
        var inWs = Character.isWhitespace(input[0])
        for (i in 1 until input.length) {
            val ws = Character.isWhitespace(input[i])
            if (ws != inWs) {
                result.add(input.substring(start, i))
                start = i
                inWs = ws
            }
        }
        result.add(input.substring(start))
        return result
    }
}
