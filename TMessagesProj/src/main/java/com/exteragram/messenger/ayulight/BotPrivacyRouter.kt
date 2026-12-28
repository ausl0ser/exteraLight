/*

 This is the source code of exteraLight for Android.

 Licensed under the GNU GPL v. 3 or later.

*/

package com.exteragram.messenger.ayulight

import android.os.Bundle
import android.os.SystemClock
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.exteragram.messenger.exteralight.compose.ExteraComposeBottomSheet
import com.exteragram.messenger.exteralight.compose.ExteraIcons
import com.exteragram.messenger.exteralight.compose.ExteraSegmentedRadioRow
import org.telegram.messenger.AndroidUtilities
import org.telegram.messenger.DialogObject
import org.telegram.messenger.LocaleController
import org.telegram.messenger.MessageObject
import org.telegram.messenger.MessagesController
import org.telegram.messenger.R
import org.telegram.messenger.SendMessagesHelper
import org.telegram.messenger.UserConfig
import org.telegram.messenger.UserObject
import org.telegram.tgnet.ConnectionsManager
import org.telegram.tgnet.TLRPC
import org.telegram.ui.ActionBar.BaseFragment
import org.telegram.ui.ChatActivity
import org.telegram.ui.Components.BulletinFactory
import org.telegram.ui.LaunchActivity
import org.telegram.ui.bots.BotWebViewSheet
import org.telegram.ui.bots.WebViewRequestProps
import java.lang.ref.WeakReference
import java.util.concurrent.ConcurrentHashMap

object BotPrivacyRouter {

    fun interface TargetAccountCallback {
        fun onAccountSelected(targetAccount: Int)
    }

    data class AccountInfo(
        val slot: Int,
        val userId: Long,
        val displayName: String,
        val username: String?,
        val isPrivacyAccount: Boolean,
        val isCurrent: Boolean,
    )

    private const val BYPASS_TTL_MS = 10_000L

    private val pendingBypasses = ConcurrentHashMap<Pair<Int, Long>, Long>()

    private fun pruneExpiredBypasses(now: Long) {
        val iterator = pendingBypasses.entries.iterator()
        while (iterator.hasNext()) {
            if (iterator.next().value <= now) {
                iterator.remove()
            }
        }
    }

    private fun markBypass(account: Int, botId: Long) {
        if (botId <= 0L) return
        val now = SystemClock.elapsedRealtime()
        pruneExpiredBypasses(now)
        pendingBypasses[account to botId] = now + BYPASS_TTL_MS
    }

    private fun consumeBypass(account: Int, botId: Long): Boolean {
        if (botId <= 0L) return false
        val now = SystemClock.elapsedRealtime()
        pruneExpiredBypasses(now)
        val expiry = pendingBypasses.remove(account to botId) ?: return false
        return expiry > now
    }

    @JvmStatic
    fun isBypassing(account: Int, botId: Long): Boolean {
        if (botId <= 0L) return false
        val now = SystemClock.elapsedRealtime()
        pruneExpiredBypasses(now)
        val expiry = pendingBypasses[account to botId] ?: return false
        return expiry > now
    }

    private fun isFragmentAlive(fragment: BaseFragment?): Boolean {
        val act = fragment?.parentActivity ?: return false
        return !act.isFinishing && !fragment.isFinished
    }

    @JvmStatic
    fun findAccountSlotByUserId(userId: Long): Int {
        if (userId <= 0L) return -1
        for (slot in 0 until UserConfig.MAX_ACCOUNT_COUNT) {
            try {
                val uc = UserConfig.getInstance(slot)
                if (uc.isClientActivated && uc.getClientUserId() == userId) {
                    return slot
                }
            } catch (_: Throwable) {
            }
        }
        return -1
    }

    @JvmStatic
    fun getActivatedAccountSlots(): IntArray {
        val out = ArrayList<Int>(4)
        for (slot in 0 until UserConfig.MAX_ACCOUNT_COUNT) {
            try {
                if (UserConfig.getInstance(slot).isClientActivated) {
                    out.add(slot)
                }
            } catch (_: Throwable) {
            }
        }
        return out.toIntArray()
    }

    @JvmStatic
    fun hasMultipleActivatedAccounts(): Boolean {
        var count = 0
        for (slot in 0 until UserConfig.MAX_ACCOUNT_COUNT) {
            try {
                if (UserConfig.getInstance(slot).isClientActivated) {
                    count++
                    if (count >= 2) return true
                }
            } catch (_: Throwable) {
            }
        }
        return false
    }

    @JvmStatic
    fun getActivatedAccounts(currentAccount: Int): List<AccountInfo> {
        val privacyUserId = AyuLightConfig.botPrivacyUserId
        val result = ArrayList<AccountInfo>()
        for (slot in 0 until UserConfig.MAX_ACCOUNT_COUNT) {
            try {
                val uc = UserConfig.getInstance(slot)
                if (!uc.isClientActivated) continue
                val uid = uc.getClientUserId()
                val user = uc.getCurrentUser()
                val name = UserObject.getUserName(user).takeIf { !it.isNullOrBlank() } ?: "Аккаунт ${slot + 1}"
                val username = user?.let { UserObject.getPublicUsername(it) }?.takeIf { it.isNotBlank() }
                result.add(
                    AccountInfo(
                        slot = slot,
                        userId = uid,
                        displayName = name,
                        username = username,
                        isPrivacyAccount = privacyUserId != 0L && uid == privacyUserId,
                        isCurrent = slot == currentAccount,
                    ),
                )
            } catch (_: Throwable) {
            }
        }
        return result
    }

    @JvmStatic
    fun getPrivacyAccountLabel(): String {
        val privacyUserId = AyuLightConfig.botPrivacyUserId
        if (privacyUserId == 0L) return "Выкл."
        val slot = findAccountSlotByUserId(privacyUserId)
        if (slot < 0) return "Не найден"
        val user = try {
            UserConfig.getInstance(slot).getCurrentUser()
        } catch (_: Throwable) {
            null
        }
        val name = UserObject.getUserName(user).takeIf { !it.isNullOrBlank() } ?: "Аккаунт ${slot + 1}"
        return name
    }

    @JvmStatic
    fun hasExistingBotDialogLocally(account: Int, botId: Long): Boolean {
        if (botId <= 0L) return false
        return try {
            val mc = MessagesController.getInstance(account)
            val dictDialog = mc.dialogs_dict.get(botId)
            if (dictDialog != null && isNonEmptyDialog(dictDialog)) {
                return true
            }
            if ((mc.dialogs_read_inbox_max.get(botId) ?: 0) > 0 || (mc.dialogs_read_outbox_max.get(botId) ?: 0) > 0) {
                return true
            }
            val archived = mc.getDialogs(1)
            if (archived != null) {
                for (i in 0 until archived.size) {
                    val d = archived[i]
                    if (d != null && d.id == botId && isNonEmptyDialog(d)) {
                        return true
                    }
                }
            }
            if (SendMessagesHelper.getInstance(account).isSendingMessageIdDialog(botId)) {
                return true
            }
            false
        } catch (_: Throwable) {
            false
        }
    }

    private fun isNonEmptyDialog(dialog: TLRPC.Dialog): Boolean {
        return dialog.top_message != 0 || dialog.read_inbox_max_id != 0 || dialog.read_outbox_max_id != 0
    }

    @JvmStatic
    @JvmOverloads
    fun shouldIntercept(
        currentAccount: Int,
        botUser: TLRPC.User?,
        isSecretChat: Boolean = false,
        isGroupBot: Boolean = false,
        isInlineSwitchToPm: Boolean = false,
    ): Boolean {
        if (botUser == null || !botUser.bot) return false
        if (isSecretChat || isGroupBot || isInlineSwitchToPm) return false
        if (consumeBypass(currentAccount, botUser.id)) return false
        val privacyUserId = AyuLightConfig.botPrivacyUserId
        val alwaysAsk = AyuLightConfig.botPrivacyAlwaysAsk
        if (privacyUserId == 0L && !alwaysAsk) return false
        if (!hasMultipleActivatedAccounts()) return false
        val targetSlot = if (privacyUserId != 0L) findAccountSlotByUserId(privacyUserId) else -1
        if (!alwaysAsk && (targetSlot < 0 || targetSlot == currentAccount)) return false
        if (hasExistingBotDialogLocally(currentAccount, botUser.id)) return false
        return true
    }

    /**
     * Проверяет существование диалога с ботом (локально и через TL_messages_getPeerDialogs,
     * никогда не отправляя /start) и решает, в каком аккаунте продолжить.
     */
    @JvmStatic
    fun checkAndRoute(
        fragment: BaseFragment?,
        currentAccount: Int,
        botUser: TLRPC.User,
        onProceed: (targetAccount: Int) -> Unit,
    ) {
        val botId = botUser.id
        if (hasExistingBotDialogLocally(currentAccount, botId)) {
            onProceed(currentAccount)
            return
        }

        val weakFrag = WeakReference(fragment)
        val mc = MessagesController.getInstance(currentAccount)
        val inputPeer = try {
            val existing = mc.getInputPeer(botUser.id)
            if (existing != null && existing !is TLRPC.TL_inputPeerEmpty &&
                !(existing is TLRPC.TL_inputPeerUser && existing.access_hash == 0L)
            ) {
                existing
            } else if (botUser.access_hash != 0L) {
                TLRPC.TL_inputPeerUser().apply {
                    user_id = botUser.id
                    access_hash = botUser.access_hash
                }
            } else {
                existing
            }
        } catch (_: Throwable) {
            null
        }
        if (inputPeer == null || (inputPeer is TLRPC.TL_inputPeerUser && inputPeer.access_hash == 0L)) {
            proceedForNewBotDialog(weakFrag.get(), currentAccount, botUser, onProceed)
            return
        }

        val req = TLRPC.TL_messages_getPeerDialogs().apply {
            peers.add(
                TLRPC.TL_inputDialogPeer().apply {
                    peer = inputPeer
                },
            )
        }
        ConnectionsManager.getInstance(currentAccount).sendRequest(req) { response, error ->
            AndroidUtilities.runOnUIThread {
                val frag = weakFrag.get()
                if (fragment != null && !isFragmentAlive(frag)) return@runOnUIThread

                if (error != null || response !is TLRPC.TL_messages_peerDialogs) {
                    // При сетевой ошибке не блокируем пользователя и не делаем ложный свитч
                    onProceed(currentAccount)
                    return@runOnUIThread
                }

                var existsOnServer = false
                for (i in 0 until response.dialogs.size) {
                    val d = response.dialogs[i] ?: continue
                    DialogObject.initDialog(d)
                    if (d.id == botId && isNonEmptyDialog(d)) {
                        existsOnServer = true
                        break
                    }
                }
                if (!existsOnServer) {
                    for (i in 0 until response.messages.size) {
                        val m = response.messages[i] ?: continue
                        if (m.id > 0 && MessageObject.getDialogId(m) == botId) {
                            existsOnServer = true
                            break
                        }
                    }
                }

                if (existsOnServer) {
                    onProceed(currentAccount)
                } else {
                    proceedForNewBotDialog(frag, currentAccount, botUser, onProceed)
                }
            }
        }
    }

    private fun proceedForNewBotDialog(
        fragment: BaseFragment?,
        currentAccount: Int,
        botUser: TLRPC.User,
        onProceed: (targetAccount: Int) -> Unit,
    ) {
        val alwaysAsk = AyuLightConfig.botPrivacyAlwaysAsk
        val privacyUserId = AyuLightConfig.botPrivacyUserId
        val targetSlot = if (privacyUserId != 0L) findAccountSlotByUserId(privacyUserId) else -1

        if (alwaysAsk && hasMultipleActivatedAccounts() && isFragmentAlive(fragment)) {
            val botName = UserObject.getUserName(botUser).takeIf { !it.isNullOrBlank() } ?: "бот"
            showAccountPicker(fragment, currentAccount, botName) { chosenSlot ->
                if (chosenSlot != currentAccount) {
                    switchToAccountAndRun(chosenSlot) { onProceed(chosenSlot) }
                } else {
                    onProceed(currentAccount)
                }
            }
            return
        }

        if (targetSlot >= 0 && targetSlot != currentAccount) {
            switchToAccountAndRun(targetSlot) { onProceed(targetSlot) }
            return
        }

        onProceed(currentAccount)
    }

    private fun switchToAccountAndRun(targetAccount: Int, afterSwitch: () -> Unit) {
        val activity = LaunchActivity.instance
        if (activity == null || activity.isFinishing || activity.isDestroyed) {
            afterSwitch()
            return
        }
        try {
            if (UserConfig.selectedAccount != targetAccount) {
                activity.switchToAccount(targetAccount, true)
            }
        } catch (_: Throwable) {
            afterSwitch()
            return
        }
        AndroidUtilities.runOnUIThread {
            afterSwitch()
        }
    }

    /**
     * Точка входа для перехвата открытия чата с ботом из MessagesController и ChatActivity (Фаза 4).
     * Возвращает `true`, если открытие перехвачено и будет выполнено асинхронно.
     */
    @JvmStatic
    @JvmOverloads
    fun routeOpenBotChat(
        fragment: BaseFragment?,
        currentAccount: Int,
        botUser: TLRPC.User?,
        closeLast: Boolean = false,
        isSecretChat: Boolean = false,
        isGroupBot: Boolean = false,
        isInlineSwitchToPm: Boolean = false,
    ): Boolean {
        if (!shouldIntercept(currentAccount, botUser, isSecretChat, isGroupBot, isInlineSwitchToPm)) {
            return false
        }
        val safeBot = botUser ?: return false
        val weakFrag = WeakReference(fragment)
        checkAndRoute(fragment, currentAccount, safeBot) { targetAccount ->
            val targetFrag = if (targetAccount == currentAccount) {
                weakFrag.get()
            } else {
                LaunchActivity.getLastFragment()
            }
            if (!isFragmentAlive(targetFrag)) return@checkAndRoute
            openBotChatInAccount(targetFrag!!, targetAccount, safeBot, closeLast && targetAccount == currentAccount)
        }
        return true
    }

    /**
     * Удобный перехватчик для произвольного действия открытия бота в ChatActivity (Фаза 4).
     * Возвращает `true`, если действие перехвачено.
     */
    @JvmStatic
    @JvmOverloads
    fun routeOpenBotAction(
        fragment: BaseFragment?,
        currentAccount: Int,
        botUser: TLRPC.User?,
        isSecretChat: Boolean = false,
        isGroupBot: Boolean = false,
        isInlineSwitchToPm: Boolean = false,
        onProceed: TargetAccountCallback,
    ): Boolean {
        if (!shouldIntercept(currentAccount, botUser, isSecretChat, isGroupBot, isInlineSwitchToPm)) {
            return false
        }
        val safeBot = botUser ?: return false
        checkAndRoute(fragment, currentAccount, safeBot) { targetAccount ->
            onProceed.onAccountSelected(targetAccount)
        }
        return true
    }

    /**
     * Точка входа для перехвата открытия Mini App (WebView) из LaunchActivity.
     * Возвращает `true`, если запуск перехвачен и будет продолжен асинхронно.
     */
    @JvmStatic
    fun routeOpenWebView(
        fragment: BaseFragment?,
        currentAccount: Int,
        botUser: TLRPC.User?,
        onOpenInAccount: TargetAccountCallback,
    ): Boolean {
        if (!shouldIntercept(currentAccount, botUser, false, false, false)) {
            return false
        }
        val safeBot = botUser ?: return false
        checkAndRoute(fragment, currentAccount, safeBot) { targetAccount ->
            onOpenInAccount.onAccountSelected(targetAccount)
        }
        return true
    }

    private fun openBotChatInAccount(
        fragment: BaseFragment,
        targetAccount: Int,
        botUser: TLRPC.User,
        closeLast: Boolean,
    ) {
        val mc = MessagesController.getInstance(targetAccount)
        val localUser = mc.getUser(botUser.id)
        if (localUser != null && !localUser.min && localUser.access_hash != 0L) {
            markBypass(targetAccount, localUser.id)
            val args = Bundle().apply { putLong("user_id", localUser.id) }
            fragment.presentFragment(ChatActivity(args), closeLast)
            return
        }
        val username = UserObject.getPublicUsername(botUser)
        if (!username.isNullOrBlank()) {
            markBypass(targetAccount, botUser.id)
            mc.openByUserName(username, fragment, 1)
            return
        }
        markBypass(targetAccount, botUser.id)
        mc.openChatOrProfileWith(botUser, null, fragment, 1, closeLast)
    }

    /**
     * Показывает M3E-шторку выбора аккаунта для открытия бота или Mini App.
     */
    @JvmStatic
    fun showAccountPicker(
        fragment: BaseFragment?,
        currentAccount: Int,
        botTitle: String?,
        onSelected: TargetAccountCallback,
    ) {
        if (!isFragmentAlive(fragment)) return
        val accounts = getActivatedAccounts(currentAccount)
        if (accounts.size < 2) {
            onSelected.onAccountSelected(currentAccount)
            return
        }
        val safeFrag = fragment!!
        val weakFrag = WeakReference(safeFrag)
        val sheet = AccountPickerSheet(
            hostFragment = safeFrag,
            accounts = accounts,
            botTitle = botTitle,
            onPicked = { slot ->
                AndroidUtilities.runOnUIThread {
                    if (isFragmentAlive(weakFrag.get()) || LaunchActivity.instance != null) {
                        onSelected.onAccountSelected(slot)
                    }
                }
            },
        )
        try {
            sheet.show()
        } catch (_: Throwable) {
        }
    }

    /**
     * Переключает на [targetAccount] (если нужно) и переоткрывает Mini App с резолвом access_hash.
     */
    @JvmStatic
    fun reopenWebViewInAccount(
        targetAccount: Int,
        props: WebViewRequestProps?,
        botUser: TLRPC.User?,
        defaultFullsize: Boolean,
        fullscreen: Boolean,
        wasOpenedByLinkIntent: Boolean,
    ) {
        if (props == null) return
        val sourceAccount = props.currentAccount
        val username = botUser?.let { UserObject.getPublicUsername(it) }
            ?: props.botUser?.let { UserObject.getPublicUsername(it) }

        switchToAccountAndRun(targetAccount) {
            val activity = LaunchActivity.instance ?: return@switchToAccountAndRun
            val lastFragment = LaunchActivity.getLastFragment() ?: return@switchToAccountAndRun
            val mc = MessagesController.getInstance(targetAccount)
            val localBot = mc.getUser(props.botId)
            if (targetAccount == sourceAccount || (localBot != null && !localBot.min && localBot.access_hash != 0L)) {
                openWebViewSheetWithUser(
                    activity = activity,
                    lastFragment = lastFragment,
                    targetAccount = targetAccount,
                    props = props,
                    resolvedUser = localBot ?: botUser ?: props.botUser,
                    defaultFullsize = defaultFullsize,
                    fullscreen = fullscreen,
                    wasOpenedByLinkIntent = wasOpenedByLinkIntent,
                )
            } else if (!username.isNullOrBlank()) {
                val resolveReq = TLRPC.TL_contacts_resolveUsername().apply {
                    this.username = username
                }
                ConnectionsManager.getInstance(targetAccount).sendRequest(resolveReq) { response, error ->
                    AndroidUtilities.runOnUIThread {
                        val act = LaunchActivity.instance ?: return@runOnUIThread
                        val lf = LaunchActivity.getLastFragment() ?: return@runOnUIThread
                        if (error == null && response is TLRPC.TL_contacts_resolvedPeer) {
                            mc.putUsers(response.users, false)
                            mc.putChats(response.chats, false)
                            val resolved = response.users.firstOrNull { it.id == props.botId }
                                ?: response.users.firstOrNull()
                            if (resolved != null) {
                                openWebViewSheetWithUser(
                                    activity = act,
                                    lastFragment = lf,
                                    targetAccount = targetAccount,
                                    props = props,
                                    resolvedUser = resolved,
                                    defaultFullsize = defaultFullsize,
                                    fullscreen = fullscreen,
                                    wasOpenedByLinkIntent = wasOpenedByLinkIntent,
                                )
                            } else {
                                showResolveError(act, lf, "Не удалось найти бота в выбранном аккаунте")
                            }
                        } else {
                            showResolveError(act, lf, "Не удалось открыть бота в выбранном аккаунте")
                        }
                    }
                }
            }
        }
    }

    private fun showResolveError(activity: LaunchActivity, fragment: BaseFragment, message: String) {
        if (activity.isFinishing || activity.isDestroyed) return
        if (isFragmentAlive(fragment) && fragment.fragmentView != null) {
            try {
                BulletinFactory.of(fragment).createErrorBulletin(message).show()
                return
            } catch (_: Throwable) {
            }
        }
        try {
            Toast.makeText(activity, message, Toast.LENGTH_SHORT).show()
        } catch (_: Throwable) {
        }
    }

    private fun openWebViewSheetWithUser(
        activity: LaunchActivity,
        lastFragment: BaseFragment,
        targetAccount: Int,
        props: WebViewRequestProps,
        resolvedUser: TLRPC.User?,
        defaultFullsize: Boolean,
        fullscreen: Boolean,
        wasOpenedByLinkIntent: Boolean,
    ) {
        if (activity.isFinishing || activity.isDestroyed || !isFragmentAlive(lastFragment)) return
        val newBotId = resolvedUser?.id ?: props.botId
        val newProps = WebViewRequestProps.of(
            targetAccount,
            newBotId,
            newBotId,
            props.buttonText,
            props.buttonUrl,
            props.type,
            0,
            0L,
            false,
            props.app,
            props.allowWrite,
            props.startParam,
            resolvedUser,
            props.flags,
            props.compact,
            props.fullscreen,
        )
        markBypass(targetAccount, newBotId)
        val sheet = BotWebViewSheet(activity, lastFragment.resourceProvider)
        sheet.setWasOpenedByLinkIntent(wasOpenedByLinkIntent)
        sheet.setDefaultFullsize(defaultFullsize)
        if (fullscreen) {
            sheet.setFullscreen(true, false)
        }
        sheet.setNeedsContext(false)
        sheet.setParentActivity(activity)
        sheet.requestWebView(lastFragment, newProps)
        sheet.show()
    }

    private class AccountPickerSheet(
        hostFragment: BaseFragment,
        private val accounts: List<AccountInfo>,
        private val botTitle: String?,
        private val onPicked: (Int) -> Unit,
    ) : ExteraComposeBottomSheet(hostFragment) {

        @OptIn(ExperimentalMaterial3ExpressiveApi::class)
        @Composable
        override fun SheetContent() {
            val scheme = MaterialTheme.colorScheme
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 12.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(
                        imageVector = ExteraIcons.Security,
                        contentDescription = null,
                        tint = scheme.primary,
                        modifier = Modifier.size(22.dp),
                    )
                    Text(
                        text = "Выберите аккаунт",
                        style = MaterialTheme.typography.titleLargeEmphasized,
                        color = scheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    text = if (!botTitle.isNullOrBlank()) {
                        "Новый бот «$botTitle» — в каком аккаунте открыть?"
                    } else {
                        "В каком аккаунте открыть этого бота?"
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = scheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(14.dp))

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 360.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap),
                ) {
                    accounts.forEachIndexed { index, acc ->
                        val subtitleParts = buildList {
                            if (!acc.username.isNullOrBlank()) add("@${acc.username}")
                            if (acc.isPrivacyAccount) add("Приватный для ботов")
                            if (acc.isCurrent) add("Текущий")
                        }
                        ExteraSegmentedRadioRow(
                            title = acc.displayName,
                            subtitle = subtitleParts.joinToString(" · ").takeIf { it.isNotEmpty() },
                            icon = if (acc.isPrivacyAccount) ExteraIcons.Security else ExteraIcons.Face,
                            selected = acc.isPrivacyAccount || (accounts.none { it.isPrivacyAccount } && acc.isCurrent),
                            index = index,
                            count = accounts.size,
                            onClick = {
                                dismiss()
                                onPicked(acc.slot)
                            },
                        )
                    }
                }

                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                ) {
                    TextButton(onClick = { dismiss() }) {
                        Text(LocaleController.getString(R.string.Cancel))
                    }
                }
            }
        }
    }
}
