package com.example.callershieldapp

import android.content.Context
import android.util.Log
import io.github.tdlibandroid.ktx.TdClient
import io.github.tdlibandroid.ktx.awaitReady
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.drinkless.tdlib.Client
import org.drinkless.tdlib.TdApi
import java.io.File
import java.util.concurrent.atomic.AtomicReference

/**
 * Запрос OSINT-боту от аккаунта пользователя через TDLib.
 * api_id и api_hash берутся из настроек, в код не зашиты.
 */
object TelegramUserClient {

    private const val TAG = "TelegramUserClient"
    private const val REPLY_TIMEOUT_MS = 45_000L
    private const val REPLY_QUIET_MS = 6_000L

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val clientRef = AtomicReference<TdClient?>(null)
    private val authState = AtomicReference<TdApi.AuthorizationState?>(null)
    private var authJob: Job? = null
    private var boundApiId: Int = 0
    private var boundApiHash: String = ""

    private val _authStatus = MutableStateFlow("Сессия не настроена")
    val authStatus: StateFlow<String> = _authStatus.asStateFlow()

    private val _isReady = MutableStateFlow(false)
    val isReady: StateFlow<Boolean> = _isReady.asStateFlow()

    fun start(context: Context) {
        val app = context.applicationContext
        val apiId = TelegramConfig.getUserApiId(app)
        val apiHash = TelegramConfig.getUserApiHash(app)
        if (apiId <= 0 || apiHash.isBlank()) {
            _authStatus.value = "Укажите api_id и api_hash"
            return
        }
        synchronized(this) {
            val current = clientRef.get()
            if (current != null && boundApiId == apiId && boundApiHash == apiHash) return
            if (current != null) {
                scope.launch { recreate(app, apiId, apiHash) }
                return
            }
            openClient(app, apiId, apiHash)
        }
    }

    fun submitPhone(context: Context, phone: String) {
        val app = context.applicationContext
        val number = phone.trim()
        if (number.isBlank()) return
        start(app)
        scope.launch {
            if (authState.get() !is TdApi.AuthorizationStateWaitPhoneNumber) {
                _authStatus.value = "Готовим вход по номеру…"
                resetSession(app)
            }
            if (waitUntilPhoneNumber() !is TdApi.AuthorizationStateWaitPhoneNumber) {
                _authStatus.value = "Не удалось перейти к вводу номера. Нажмите «Отправить код» ещё раз"
                return@launch
            }
            val client = clientRef.get() ?: run {
                _authStatus.value = "TDLib не запустился"
                return@launch
            }
            try {
                val settings = TdApi.PhoneNumberAuthenticationSettings().apply {
                    allowFlashCall = false
                    allowMissedCall = false
                    isCurrentPhoneNumber = false
                    allowSmsRetrieverApi = false
                }
                client.send(TdApi.SetAuthenticationPhoneNumber(number, settings))
                _authStatus.value = "Код отправлен в Telegram"
            } catch (e: Exception) {
                _authStatus.value = "Ошибка телефона: ${e.message}"
            }
        }
    }

    fun submitCode(code: String) {
        val client = clientRef.get() ?: return
        scope.launch {
            try {
                client.send(TdApi.CheckAuthenticationCode(code.trim()))
                _authStatus.value = "Проверяем код…"
            } catch (e: Exception) {
                _authStatus.value = "Ошибка кода: ${e.message}"
            }
        }
    }

    fun submitPassword(password: String) {
        val client = clientRef.get() ?: return
        scope.launch {
            try {
                client.send(TdApi.CheckAuthenticationPassword(password))
                _authStatus.value = "Проверяем пароль…"
            } catch (e: Exception) {
                _authStatus.value = "Ошибка пароля: ${e.message}"
            }
        }
    }

    fun lookupNumber(
        context: Context,
        phoneNumber: String,
        onDone: (success: Boolean, text: String) -> Unit
    ) {
        val app = context.applicationContext
        val phone = PhoneNumbers.normalize(phoneNumber)
        scope.launch {
            val outcome = try {
                val report = queryOsintBot(app, phone)
                TelegramConfig.saveLastResult(app, report)
                TelegramConfig.addToHistory(app, "аккаунт→бот", report, phone = phone)
                true to report
            } catch (e: Exception) {
                val message = e.message?.takeIf { it.isNotBlank() } ?: "Ошибка Telegram"
                Log.e(TAG, "lookup failed", e)
                TelegramConfig.saveLastResult(app, message)
                TelegramConfig.addToHistory(app, "аккаунт→бот", message, phone = phone)
                false to message
            }
            withContext(Dispatchers.Main) { onDone(outcome.first, outcome.second) }
        }
    }

    private suspend fun queryOsintBot(context: Context, phone: String): String {
        val bot = TelegramConfig.getUserBotUsername(context)
        if (bot.isBlank()) error("Укажите username OSINT-бота")
        if (phone.isBlank()) error("В номере нет цифр")
        ensureReady(context)
        val client = clientRef.get() ?: error("TDLib не инициализирован")

        val chat = client.send(TdApi.SearchPublicChat(bot))
        client.send(TdApi.OpenChat(chat.id))

        val collected = StringBuilder()
        val firstReply = CompletableDeferred<Unit>()
        val collector = scope.launch {
            client.updates.collect { update ->
                if (update !is TdApi.UpdateNewMessage) return@collect
                val message = update.message
                if (message.chatId != chat.id || message.isOutgoing) return@collect
                val text = extractText(message) ?: return@collect
                if (collected.isNotEmpty()) collected.append("\n\n")
                collected.append(text)
                if (!firstReply.isCompleted) firstReply.complete(Unit)
            }
        }
        try {
            val content = TdApi.InputMessageText(
                TdApi.FormattedText(phone, emptyArray()),
                null,
                true
            )
            client.send(
                TdApi.SendMessage(chat.id, null, null, null, null, content)
            )
            val gotReply = withTimeoutOrNull(REPLY_TIMEOUT_MS) { firstReply.await() } != null
            if (!gotReply) error("Бот @$bot не ответил")
            delay(REPLY_QUIET_MS)
            return collected.toString().ifBlank { error("Пустой ответ бота @$bot") }
        } finally {
            collector.cancel()
            try {
                client.send(TdApi.CloseChat(chat.id))
            } catch (e: Exception) {
                Log.w(TAG, "CloseChat failed", e)
            }
        }
    }

    private fun openClient(context: Context, apiId: Int, apiHash: String) {
        boundApiId = apiId
        boundApiHash = apiHash
        authJob?.cancel()
        _isReady.value = false
        authState.set(null)

        val filesDir = File(context.filesDir, "tdlib").apply { mkdirs() }.absolutePath
        try {
            Client.execute(TdApi.SetLogVerbosityLevel(1))
        } catch (e: Exception) {
            Log.w(TAG, "log verbosity", e)
        }
        val client = TdClient(
            filesDir = filesDir,
            apiId = apiId,
            verbosityLevel = 1,
            apiHash = apiHash
        )
        clientRef.set(client)
        client.init()
        authJob = scope.launch {
            launch {
                client.updates.collect { update ->
                    if (update is TdApi.UpdateAuthorizationState) {
                        handleAuthState(update.authorizationState)
                    }
                }
            }
            try {
                client.awaitReady()
                _isReady.value = true
                _authStatus.value = "Аккаунт авторизован"
            } catch (e: Exception) {
                Log.e(TAG, "awaitReady failed", e)
            }
        }
    }

    private suspend fun resetSession(context: Context) {
        val apiId = TelegramConfig.getUserApiId(context)
        val apiHash = TelegramConfig.getUserApiHash(context)
        val old = clientRef.getAndSet(null)
        authJob?.cancel()
        authJob = null
        authState.set(null)
        _isReady.value = false
        try {
            old?.send(TdApi.LogOut())
        } catch (e: Exception) {
            Log.w(TAG, "logOut", e)
        }
        try {
            old?.close()
        } catch (e: Exception) {
            Log.w(TAG, "close", e)
        }
        delay(500)
        File(context.filesDir, "tdlib").deleteRecursively()
        synchronized(this) {
            if (clientRef.get() == null && apiId > 0 && apiHash.isNotBlank()) {
                openClient(context, apiId, apiHash)
            }
        }
    }

    private suspend fun waitUntilPhoneNumber(): TdApi.AuthorizationState? {
        repeat(60) {
            val state = authState.get()
            if (state is TdApi.AuthorizationStateWaitPhoneNumber) return state
            delay(250)
        }
        return authState.get()
    }

    private suspend fun recreate(context: Context, apiId: Int, apiHash: String) {
        val old = clientRef.getAndSet(null)
        authJob?.cancel()
        authJob = null
        try {
            old?.close()
        } catch (e: Exception) {
            Log.w(TAG, "close", e)
        }
        delay(400)
        if (boundApiId != apiId || boundApiHash != apiHash) {
            File(context.filesDir, "tdlib").deleteRecursively()
        }
        synchronized(this) {
            if (clientRef.get() == null) openClient(context, apiId, apiHash)
        }
    }

    private suspend fun ensureReady(context: Context) {
        if (_isReady.value && clientRef.get() != null) return
        start(context)
        val ready = withTimeoutOrNull(90_000) {
            while (!_isReady.value) delay(200)
            true
        } == true
        if (!ready) error(_authStatus.value.ifBlank { "Нужна авторизация Telegram" })
    }

    private fun handleAuthState(state: TdApi.AuthorizationState) {
        authState.set(state)
        when (state) {
            is TdApi.AuthorizationStateWaitTdlibParameters -> {
                _authStatus.value = "Инициализация TDLib…"
            }
            is TdApi.AuthorizationStateWaitPhoneNumber -> {
                _isReady.value = false
                _authStatus.value = "Введите номер и отправьте код"
            }
            is TdApi.AuthorizationStateWaitCode -> {
                _isReady.value = false
                _authStatus.value = "Введите код из Telegram"
            }
            is TdApi.AuthorizationStateWaitPassword -> {
                _isReady.value = false
                val hint = state.passwordHint?.takeIf { it.isNotBlank() } ?: "2FA"
                _authStatus.value = "Введите облачный пароль ($hint)"
            }
            is TdApi.AuthorizationStateWaitOtherDeviceConfirmation -> {
                _isReady.value = false
                _authStatus.value = "Нажмите «Отправить код»"
            }
            is TdApi.AuthorizationStateReady -> {
                _isReady.value = true
                _authStatus.value = "Сессия сохранена, аккаунт авторизован"
            }
            is TdApi.AuthorizationStateClosing,
            is TdApi.AuthorizationStateClosed -> {
                _isReady.value = false
                _authStatus.value = "Сессия закрыта"
            }
            else -> {
                _authStatus.value = state.javaClass.simpleName
            }
        }
    }

    private fun extractText(message: TdApi.Message): String? {
        val content = message.content
        return if (content is TdApi.MessageText) content.text?.text?.takeIf { it.isNotBlank() } else null
    }
}
