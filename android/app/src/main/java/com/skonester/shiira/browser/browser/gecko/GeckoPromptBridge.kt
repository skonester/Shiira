package com.skonester.shiira.browser.browser.gecko

import android.content.Context
import android.net.Uri
import java.lang.ref.WeakReference
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.mozilla.geckoview.AllowOrDeny
import org.mozilla.geckoview.GeckoResult
import org.mozilla.geckoview.GeckoSession
import org.mozilla.geckoview.GeckoSession.PromptDelegate

/**
 * Bridges Mozilla GeckoView's [PromptDelegate] callbacks (JS alert/confirm/prompt, HTML `<select>`
 * dropdowns, `<input type="file">` pickers, HTTP Basic/Digest auth, Date/Time/Color pickers,
 * beforeunload confirmations, form repost confirmations, and popup permission requests) to a
 * reactive [StateFlow] rendered by Material 3 Compose dialogs in `GeckoPromptDialogHost`.
 */
object GeckoPromptBridge {

    @Volatile
    var popupsAllowed: Boolean = false

    private val nextPromptId = AtomicLong(1L)

    fun shouldAutoAllowPopup(allowed: Boolean = popupsAllowed): Boolean = allowed

    sealed class PendingPrompt {
        internal abstract val result: GeckoResult<PromptDelegate.PromptResponse>
        abstract fun dismiss()

        data class Alert(
            val title: String,
            val message: String,
            private val prompt: PromptDelegate.AlertPrompt,
            override val result: GeckoResult<PromptDelegate.PromptResponse>
        ) : PendingPrompt() {
            override fun dismiss() {
                completeOnce(result) { prompt.dismiss() }
            }
        }

        data class Confirm(
            val title: String,
            val message: String,
            private val prompt: PromptDelegate.ButtonPrompt,
            override val result: GeckoResult<PromptDelegate.PromptResponse>
        ) : PendingPrompt() {
            fun confirm(positive: Boolean) {
                completeOnce(result) {
                    prompt.confirm(
                        if (positive) PromptDelegate.ButtonPrompt.Type.POSITIVE
                        else PromptDelegate.ButtonPrompt.Type.NEGATIVE
                    )
                }
            }

            override fun dismiss() {
                completeOnce(result) { prompt.dismiss() }
            }
        }

        data class TextInput(
            val title: String,
            val message: String,
            val defaultValue: String,
            private val prompt: PromptDelegate.TextPrompt,
            override val result: GeckoResult<PromptDelegate.PromptResponse>
        ) : PendingPrompt() {
            fun confirm(text: String) {
                completeOnce(result) { prompt.confirm(text) }
            }

            override fun dismiss() {
                completeOnce(result) { prompt.dismiss() }
            }
        }

        data class ChoiceItem(
            val id: String,
            val label: String,
            val selected: Boolean,
            val disabled: Boolean
        )

        data class Choice(
            val title: String,
            val message: String,
            val isMultiple: Boolean,
            val items: List<ChoiceItem>,
            private val prompt: PromptDelegate.ChoicePrompt,
            override val result: GeckoResult<PromptDelegate.PromptResponse>
        ) : PendingPrompt() {
            fun confirmSingle(id: String) {
                completeOnce(result) { prompt.confirm(id) }
            }

            fun confirmMultiple(ids: Array<String>) {
                completeOnce(result) { prompt.confirm(ids) }
            }

            override fun dismiss() {
                completeOnce(result) { prompt.dismiss() }
            }
        }

        data class FilePicker(
            val title: String,
            val allowMultiple: Boolean,
            val mimeTypes: Array<String>,
            private val prompt: PromptDelegate.FilePrompt,
            override val result: GeckoResult<PromptDelegate.PromptResponse>,
            val id: Long = nextPromptId.getAndIncrement(),
            private val sessionRef: WeakReference<GeckoSession> = WeakReference(null),
            val isPrivate: Boolean = false
        ) : PendingPrompt() {
            fun isSessionAlive(): Boolean {
                val session = sessionRef.get() ?: return false
                return runCatching { session.isOpen }.getOrDefault(false)
            }

            fun confirm(context: Context, uris: List<Uri>) {
                val capped = FilePickerHelper.filterReadableUploadUris(
                    FilePickerHelper.resolveSelection(uris, allowMultiple)
                )
                if (capped.isEmpty() || !isSessionAlive()) {
                    android.util.Log.w(
                        "GeckoPromptBridge",
                        "FilePicker confirm aborted: valid=${capped.size}, alive=${isSessionAlive()}"
                    )
                    dismiss()
                    return
                }
                if (!FilePickerHelper.promptGuard.tryMarkCompleted(id)) return
                val appCtx = context.applicationContext ?: context
                completeOnce(result) {
                    if (allowMultiple) {
                        prompt.confirm(appCtx, capped.toTypedArray())
                    } else {
                        prompt.confirm(appCtx, capped.first())
                    }
                }
            }

            override fun dismiss() {
                if (!FilePickerHelper.promptGuard.tryMarkCompleted(id)) return
                completeOnce(result) { prompt.dismiss() }
            }
        }

        data class Auth(
            val title: String,
            val message: String,
            val defaultUsername: String,
            val passwordOnly: Boolean,
            private val prompt: PromptDelegate.AuthPrompt,
            override val result: GeckoResult<PromptDelegate.PromptResponse>
        ) : PendingPrompt() {
            fun confirm(username: String, password: String) {
                completeOnce(result) {
                    if (passwordOnly) prompt.confirm(password)
                    else prompt.confirm(username, password)
                }
            }

            override fun dismiss() {
                completeOnce(result) { prompt.dismiss() }
            }
        }

        data class DateTime(
            val title: String,
            val type: Int,
            val defaultValue: String,
            val minValue: String,
            val maxValue: String,
            private val prompt: PromptDelegate.DateTimePrompt,
            override val result: GeckoResult<PromptDelegate.PromptResponse>
        ) : PendingPrompt() {
            fun confirm(value: String) {
                completeOnce(result) { prompt.confirm(value) }
            }

            override fun dismiss() {
                completeOnce(result) { prompt.dismiss() }
            }
        }

        data class ColorPicker(
            val title: String,
            val defaultHex: String,
            private val prompt: PromptDelegate.ColorPrompt,
            override val result: GeckoResult<PromptDelegate.PromptResponse>
        ) : PendingPrompt() {
            fun confirm(hexColor: String) {
                completeOnce(result) { prompt.confirm(hexColor) }
            }

            override fun dismiss() {
                completeOnce(result) { prompt.dismiss() }
            }
        }

        data class BeforeUnload(
            val title: String,
            private val prompt: PromptDelegate.BeforeUnloadPrompt,
            override val result: GeckoResult<PromptDelegate.PromptResponse>
        ) : PendingPrompt() {
            fun confirm(leave: Boolean) {
                completeOnce(result) {
                    prompt.confirm(if (leave) AllowOrDeny.ALLOW else AllowOrDeny.DENY)
                }
            }

            override fun dismiss() {
                confirm(false)
            }
        }

        data class RepostConfirm(
            val title: String,
            private val prompt: PromptDelegate.RepostConfirmPrompt,
            override val result: GeckoResult<PromptDelegate.PromptResponse>
        ) : PendingPrompt() {
            fun confirm(resend: Boolean) {
                completeOnce(result) {
                    prompt.confirm(if (resend) AllowOrDeny.ALLOW else AllowOrDeny.DENY)
                }
            }

            override fun dismiss() {
                confirm(false)
            }
        }

        data class PopupRequest(
            val title: String,
            val targetUri: String,
            private val prompt: PromptDelegate.PopupPrompt,
            override val result: GeckoResult<PromptDelegate.PromptResponse>
        ) : PendingPrompt() {
            fun confirm(allow: Boolean) {
                completeOnce(result) {
                    prompt.confirm(if (allow) AllowOrDeny.ALLOW else AllowOrDeny.DENY)
                }
            }

            override fun dismiss() {
                confirm(false)
            }
        }
    }

    private data class QueuedEntry(
        val session: GeckoSession?,
        val prompt: PendingPrompt
    )

    private val promptLock = Any()
    private val promptQueue = ArrayDeque<QueuedEntry>()
    private var currentEntry: QueuedEntry? = null
    private val completedResults = java.util.Collections.newSetFromMap(
        java.util.IdentityHashMap<GeckoResult<PromptDelegate.PromptResponse>, Boolean>()
    )

    private val _activePrompt = MutableStateFlow<PendingPrompt?>(null)
    val activePrompt: StateFlow<PendingPrompt?> = _activePrompt.asStateFlow()

    private fun completeOnce(
        result: GeckoResult<PromptDelegate.PromptResponse>,
        buildResponse: () -> PromptDelegate.PromptResponse
    ) {
        var shouldComplete = false
        synchronized(promptLock) {
            if (!completedResults.contains(result)) {
                completedResults.add(result)
                shouldComplete = true
                if (currentEntry?.prompt?.result === result) {
                    val next = promptQueue.removeFirstOrNull()
                    currentEntry = next
                    _activePrompt.value = next?.prompt
                } else {
                    val iter = promptQueue.iterator()
                    while (iter.hasNext()) {
                        if (iter.next().prompt.result === result) {
                            iter.remove()
                            break
                        }
                    }
                }
                if (completedResults.size > 64) {
                    completedResults.clear()
                }
            }
        }
        if (shouldComplete) {
            runCatching { result.complete(buildResponse()) }
                .onFailure { err -> android.util.Log.e("GeckoPromptBridge", "Prompt completion failed", err) }
        }
    }

    private fun present(session: GeckoSession?, prompt: PendingPrompt) {
        synchronized(promptLock) {
            val entry = QueuedEntry(session, prompt)
            if (currentEntry == null) {
                currentEntry = entry
                _activePrompt.value = prompt
            } else {
                promptQueue.addLast(entry)
            }
        }
    }

    /**
     * Dismisses and removes all active and queued prompts belonging to [session] when its tab or
     * popup closes, advancing the prompt queue cleanly for any remaining open tabs.
     */
    fun dismissPromptsForSession(session: GeckoSession) {
        val toDismiss = mutableListOf<PendingPrompt>()
        synchronized(promptLock) {
            val iter = promptQueue.iterator()
            while (iter.hasNext()) {
                val entry = iter.next()
                if (entry.session === session) {
                    toDismiss.add(entry.prompt)
                    iter.remove()
                }
            }
            val current = currentEntry
            if (current != null && current.session === session) {
                toDismiss.add(current.prompt)
                val next = promptQueue.removeFirstOrNull()
                currentEntry = next
                _activePrompt.value = next?.prompt
            }
        }
        toDismiss.forEach { runCatching { it.dismiss() } }
    }

    fun dismissAllPrompts() {
        val toDismiss = mutableListOf<PendingPrompt>()
        synchronized(promptLock) {
            currentEntry?.let { toDismiss.add(it.prompt) }
            promptQueue.forEach { toDismiss.add(it.prompt) }
            promptQueue.clear()
            currentEntry = null
            _activePrompt.value = null
        }
        toDismiss.forEach { runCatching { it.dismiss() } }
    }

    internal fun pendingQueueCount(): Int = synchronized(promptLock) {
        (if (currentEntry != null) 1 else 0) + promptQueue.size
    }

    fun createDelegate(): PromptDelegate = object : PromptDelegate {

        override fun onAlertPrompt(
            session: GeckoSession,
            prompt: PromptDelegate.AlertPrompt
        ): GeckoResult<PromptDelegate.PromptResponse> {
            val res = GeckoResult<PromptDelegate.PromptResponse>()
            present(
                session,
                PendingPrompt.Alert(
                    title = prompt.title.orEmpty().ifBlank { "Page message" },
                    message = prompt.message.orEmpty(),
                    prompt = prompt,
                    result = res
                )
            )
            return res
        }

        override fun onButtonPrompt(
            session: GeckoSession,
            prompt: PromptDelegate.ButtonPrompt
        ): GeckoResult<PromptDelegate.PromptResponse> {
            val res = GeckoResult<PromptDelegate.PromptResponse>()
            present(
                session,
                PendingPrompt.Confirm(
                    title = prompt.title.orEmpty().ifBlank { "Confirm" },
                    message = prompt.message.orEmpty(),
                    prompt = prompt,
                    result = res
                )
            )
            return res
        }

        override fun onTextPrompt(
            session: GeckoSession,
            prompt: PromptDelegate.TextPrompt
        ): GeckoResult<PromptDelegate.PromptResponse> {
            val res = GeckoResult<PromptDelegate.PromptResponse>()
            present(
                session,
                PendingPrompt.TextInput(
                    title = prompt.title.orEmpty().ifBlank { "Input required" },
                    message = prompt.message.orEmpty(),
                    defaultValue = prompt.defaultValue.orEmpty(),
                    prompt = prompt,
                    result = res
                )
            )
            return res
        }

        override fun onChoicePrompt(
            session: GeckoSession,
            prompt: PromptDelegate.ChoicePrompt
        ): GeckoResult<PromptDelegate.PromptResponse> {
            val res = GeckoResult<PromptDelegate.PromptResponse>()
            val flattened = mutableListOf<PendingPrompt.ChoiceItem>()
            fun collect(choices: Array<PromptDelegate.ChoicePrompt.Choice>?) {
                choices?.forEach { c ->
                    if (!c.separator && !c.items.isNullOrEmpty()) {
                        collect(c.items)
                    } else if (!c.separator) {
                        flattened.add(
                            PendingPrompt.ChoiceItem(
                                id = c.id,
                                label = c.label.orEmpty(),
                                selected = c.selected,
                                disabled = c.disabled
                            )
                        )
                    }
                }
            }
            collect(prompt.choices)
            present(
                session,
                PendingPrompt.Choice(
                    title = prompt.title.orEmpty().ifBlank { "Choose an option" },
                    message = prompt.message.orEmpty(),
                    isMultiple = prompt.type == PromptDelegate.ChoicePrompt.Type.MULTIPLE,
                    items = flattened,
                    prompt = prompt,
                    result = res
                )
            )
            return res
        }

        override fun onFilePrompt(
            session: GeckoSession,
            prompt: PromptDelegate.FilePrompt
        ): GeckoResult<PromptDelegate.PromptResponse> {
            val res = GeckoResult<PromptDelegate.PromptResponse>()
            val isPrivate = runCatching { session.settings.usePrivateMode }.getOrDefault(false)
            present(
                session,
                PendingPrompt.FilePicker(
                    title = prompt.title.orEmpty().ifBlank { "Upload file" },
                    allowMultiple = prompt.type == PromptDelegate.FilePrompt.Type.MULTIPLE,
                    mimeTypes = prompt.mimeTypes ?: arrayOf("*/*"),
                    prompt = prompt,
                    result = res,
                    sessionRef = WeakReference(session),
                    isPrivate = isPrivate
                )
            )
            return res
        }

        override fun onAuthPrompt(
            session: GeckoSession,
            prompt: PromptDelegate.AuthPrompt
        ): GeckoResult<PromptDelegate.PromptResponse> {
            val res = GeckoResult<PromptDelegate.PromptResponse>()
            val opts = prompt.authOptions
            val isPasswordOnly = (opts.flags and PromptDelegate.AuthPrompt.AuthOptions.Flags.ONLY_PASSWORD) != 0
            present(
                session,
                PendingPrompt.Auth(
                    title = prompt.title.orEmpty().ifBlank { "Authentication required" },
                    message = prompt.message.orEmpty(),
                    defaultUsername = opts.username.orEmpty(),
                    passwordOnly = isPasswordOnly,
                    prompt = prompt,
                    result = res
                )
            )
            return res
        }

        override fun onDateTimePrompt(
            session: GeckoSession,
            prompt: PromptDelegate.DateTimePrompt
        ): GeckoResult<PromptDelegate.PromptResponse> {
            val res = GeckoResult<PromptDelegate.PromptResponse>()
            present(
                session,
                PendingPrompt.DateTime(
                    title = prompt.title.orEmpty().ifBlank {
                        when (prompt.type) {
                            PromptDelegate.DateTimePrompt.Type.DATE -> "Select date"
                            PromptDelegate.DateTimePrompt.Type.TIME -> "Select time"
                            PromptDelegate.DateTimePrompt.Type.DATETIME_LOCAL -> "Select date & time"
                            PromptDelegate.DateTimePrompt.Type.MONTH -> "Select month"
                            PromptDelegate.DateTimePrompt.Type.WEEK -> "Select week"
                            else -> "Select date or time"
                        }
                    },
                    type = prompt.type,
                    defaultValue = prompt.defaultValue.orEmpty(),
                    minValue = prompt.minValue.orEmpty(),
                    maxValue = prompt.maxValue.orEmpty(),
                    prompt = prompt,
                    result = res
                )
            )
            return res
        }

        override fun onColorPrompt(
            session: GeckoSession,
            prompt: PromptDelegate.ColorPrompt
        ): GeckoResult<PromptDelegate.PromptResponse> {
            val res = GeckoResult<PromptDelegate.PromptResponse>()
            present(
                session,
                PendingPrompt.ColorPicker(
                    title = prompt.title.orEmpty().ifBlank { "Choose color" },
                    defaultHex = prompt.defaultValue.orEmpty().ifBlank { "#3B82F6" },
                    prompt = prompt,
                    result = res
                )
            )
            return res
        }

        override fun onBeforeUnloadPrompt(
            session: GeckoSession,
            prompt: PromptDelegate.BeforeUnloadPrompt
        ): GeckoResult<PromptDelegate.PromptResponse> {
            val res = GeckoResult<PromptDelegate.PromptResponse>()
            present(
                session,
                PendingPrompt.BeforeUnload(
                    title = prompt.title.orEmpty().ifBlank { "Leave site?" },
                    prompt = prompt,
                    result = res
                )
            )
            return res
        }

        override fun onRepostConfirmPrompt(
            session: GeckoSession,
            prompt: PromptDelegate.RepostConfirmPrompt
        ): GeckoResult<PromptDelegate.PromptResponse> {
            val res = GeckoResult<PromptDelegate.PromptResponse>()
            present(
                session,
                PendingPrompt.RepostConfirm(
                    title = prompt.title.orEmpty().ifBlank { "Confirm form resubmission" },
                    prompt = prompt,
                    result = res
                )
            )
            return res
        }

        override fun onPopupPrompt(
            session: GeckoSession,
            prompt: PromptDelegate.PopupPrompt
        ): GeckoResult<PromptDelegate.PromptResponse> {
            if (shouldAutoAllowPopup()) {
                return GeckoResult.fromValue(prompt.confirm(AllowOrDeny.ALLOW))
            }
            val res = GeckoResult<PromptDelegate.PromptResponse>()
            present(
                session,
                PendingPrompt.PopupRequest(
                    title = prompt.title.orEmpty().ifBlank { "Pop-up blocked" },
                    targetUri = prompt.targetUri.orEmpty(),
                    prompt = prompt,
                    result = res
                )
            )
            return res
        }
    }
}
