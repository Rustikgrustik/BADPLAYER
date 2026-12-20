@file:OptIn(ExperimentalMaterial3Api::class)

package com.example.chat.ui

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.chat.R
import com.example.chat.secret.ChatMessage
import com.example.chat.secret.DeepSeekClient
import com.example.chat.secret.DeepSeekException
import com.example.chat.secret.SecretStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

private const val SECRET_HOLD_MS = 5000L

/**
 * Кнопка «Перемешать» в верхней панели главного экрана.
 * Короткое нажатие — обычное перемешивание, удержание 5 секунд — вход в секретный чат.
 */
@Composable
fun SecretShuffleButton(
    onShuffle: () -> Unit,
    onSecretUnlock: () -> Unit,
    modifier: Modifier = Modifier
) {
    val haptics = LocalHapticFeedback.current
    val interaction = remember { MutableInteractionSource() }
    val currentOnShuffle by rememberUpdatedState(onShuffle)
    val currentOnSecret by rememberUpdatedState(onSecretUnlock)
    val shape = RoundedCornerShape(20.dp)

    Box(
        modifier = modifier
            .height(40.dp)
            .clip(shape)
            .background(MaterialTheme.colorScheme.secondaryContainer)
            .indication(interaction, LocalIndication.current)
            .pointerInput(Unit) {
                detectTapGestures(
                    onPress = { offset ->
                        val press = PressInteraction.Press(offset)
                        interaction.emit(press)
                        val released: Boolean? = withTimeoutOrNull(SECRET_HOLD_MS) { tryAwaitRelease() }
                        if (released == null) {
                            interaction.emit(PressInteraction.Cancel(press))
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            currentOnSecret()
                        } else {
                            interaction.emit(PressInteraction.Release(press))
                            if (released) currentOnShuffle()
                        }
                    }
                )
            },
        contentAlignment = Alignment.Center
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                Icons.Default.Shuffle,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
                tint = MaterialTheme.colorScheme.onSecondaryContainer
            )
            Spacer(Modifier.width(4.dp))
            Text(
                stringResource(R.string.shuffle),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
                maxLines = 1
            )
        }
    }
}

/**
 * Диалог входа: если пароль ещё не задан — предлагает его создать,
 * иначе проверяет введённый пароль.
 */
@Composable
fun SecretAccessDialog(
    onDismiss: () -> Unit,
    onUnlocked: () -> Unit
) {
    val context = LocalContext.current
    val hasPassword = remember { SecretStore.hasPassword(context) }
    var password by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }

    val shortError = stringResource(R.string.secret_password_short)
    val mismatchError = stringResource(R.string.secret_password_mismatch)
    val wrongError = stringResource(R.string.secret_password_wrong)

    fun submit() {
        if (!hasPassword) {
            when {
                password.length < SecretStore.MIN_PASSWORD_LENGTH -> error = shortError
                password != confirm -> error = mismatchError
                else -> {
                    SecretStore.setPassword(password, context)
                    onUnlocked()
                }
            }
        } else {
            if (SecretStore.verifyPassword(password, context)) {
                onUnlocked()
            } else {
                error = wrongError
            }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                stringResource(
                    if (hasPassword) R.string.secret_enter_password_title
                    else R.string.secret_set_password_title
                )
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    stringResource(
                        if (hasPassword) R.string.secret_enter_password_text
                        else R.string.secret_set_password_text
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = password,
                    onValueChange = {
                        password = it
                        error = null
                    },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = { Text(stringResource(R.string.secret_password_hint)) },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Password,
                        imeAction = if (hasPassword) ImeAction.Done else ImeAction.Next
                    ),
                    keyboardActions = KeyboardActions(
                        onDone = { if (hasPassword) submit() }
                    )
                )
                if (!hasPassword) {
                    OutlinedTextField(
                        value = confirm,
                        onValueChange = {
                            confirm = it
                            error = null
                        },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        label = { Text(stringResource(R.string.secret_password_confirm_hint)) },
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Password,
                            imeAction = ImeAction.Done
                        ),
                        keyboardActions = KeyboardActions(onDone = { submit() })
                    )
                }
                error?.let {
                    Text(
                        it,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { submit() },
                enabled = password.isNotEmpty() && (hasPassword || confirm.isNotEmpty())
            ) {
                Text(
                    stringResource(
                        if (hasPassword) R.string.secret_password_open
                        else R.string.secret_password_save
                    )
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.transfer_cancel))
            }
        }
    )
}

/** Полноэкранный секретный чат с DeepSeek. Открывается только после ввода пароля. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SecretChatDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var apiKey by remember { mutableStateOf(SecretStore.apiKey(context)) }
    var model by remember { mutableStateOf(SecretStore.model(context)) }
    val messages = remember { mutableStateListOf<ChatMessage>().apply { addAll(SecretStore.loadHistory(context)) } }
    var input by remember { mutableStateOf("") }
    var sending by remember { mutableStateOf(false) }
    var errorText by remember { mutableStateOf<String?>(null) }
    var showSettings by remember { mutableStateOf(false) }
    var showClearConfirm by remember { mutableStateOf(false) }
    var showChangePassword by remember { mutableStateOf(false) }
    var draftKey by remember(showSettings) { mutableStateOf(apiKey) }
    var draftModel by remember(showSettings) { mutableStateOf(model) }
    val listState = rememberLazyListState()

    LaunchedEffect(messages.size, sending) {
        val count = messages.size + if (sending) 1 else 0
        if (count > 0) {
            listState.animateScrollToItem((count - 1).coerceAtLeast(0))
        }
    }

    fun sendMessage() {
        val text = input.trim()
        if (text.isEmpty() || sending) return
        if (apiKey.isBlank()) {
            errorText = context.getString(R.string.secret_chat_need_key)
            return
        }
        messages.add(ChatMessage("user", text))
        input = ""
        errorText = null
        sending = true
        val snapshot = messages.toList()
        scope.launch {
            withContext(Dispatchers.IO) { SecretStore.saveHistory(snapshot, context) }
            try {
                val answer = DeepSeekClient.chat(apiKey, model, snapshot)
                val reply = ChatMessage("assistant", answer)
                messages.add(reply)
                val updated = messages.toList()
                withContext(Dispatchers.IO) { SecretStore.saveHistory(updated, context) }
            } catch (e: DeepSeekException) {
                errorText = when (e.statusCode) {
                    401 -> context.getString(R.string.secret_chat_err_key)
                    402 -> context.getString(R.string.secret_chat_err_balance)
                    429 -> context.getString(R.string.secret_chat_err_rate)
                    else -> context.getString(R.string.secret_chat_err_http, e.statusCode)
                }
            } catch (e: Exception) {
                errorText = context.getString(R.string.secret_chat_err_network)
            } finally {
                sending = false
            }
        }
    }

    Dialog(
        onDismissRequest = { if (!sending) onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background
        ) {
            Scaffold(
                modifier = Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().imePadding(),
                topBar = {
                    TopAppBar(
                        title = {
                            Column {
                                Text(stringResource(R.string.secret_chat_title))
                                if (apiKey.isNotBlank()) {
                                    Text(
                                        model,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        },
                        navigationIcon = {
                            IconButton(onClick = { if (!sending) onDismiss() }) {
                                Icon(
                                    Icons.Default.Close,
                                    contentDescription = stringResource(R.string.close)
                                )
                            }
                        },
                        actions = {
                            if (apiKey.isNotBlank()) {
                                IconButton(
                                    onClick = { showSettings = true },
                                    enabled = !sending
                                ) {
                                    Icon(
                                        Icons.Default.Settings,
                                        contentDescription = stringResource(R.string.secret_chat_settings)
                                    )
                                }
                                IconButton(
                                    onClick = { showClearConfirm = true },
                                    enabled = !sending && messages.isNotEmpty()
                                ) {
                                    Icon(
                                        Icons.Default.DeleteOutline,
                                        contentDescription = stringResource(R.string.secret_chat_clear)
                                    )
                                }
                            }
                        }
                    )
                }
            ) { padding ->
                if (apiKey.isBlank()) {
                    KeySetupContent(
                        modifier = Modifier.padding(padding),
                        apiKey = apiKey,
                        model = model,
                        onApiKeyChange = { apiKey = it },
                        onModelChange = { model = it },
                        buttonText = stringResource(R.string.secret_chat_start),
                        onConfirm = {
                            val key = apiKey.trim()
                            SecretStore.setApiKey(key, context)
                            SecretStore.setModel(model, context)
                            apiKey = key
                            errorText = null
                        }
                    )
                } else {
                    Column(
                        Modifier
                            .padding(padding)
                            .fillMaxSize()
                    ) {
                        LazyColumn(
                            state = listState,
                            modifier = Modifier.weight(1f).fillMaxWidth(),
                            contentPadding = PaddingValues(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (messages.isEmpty() && !sending) {
                                item {
                                    Text(
                                        stringResource(R.string.secret_chat_empty),
                                        modifier = Modifier.fillMaxWidth().padding(top = 48.dp, start = 16.dp, end = 16.dp),
                                        textAlign = TextAlign.Center,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        style = MaterialTheme.typography.bodyMedium
                                    )
                                }
                            }
                            items(messages.size) { index ->
                                ChatBubble(messages[index])
                            }
                            if (sending) {
                                item { TypingBubble() }
                            }
                        }
                        errorText?.let { err ->
                            Text(
                                err,
                                color = MaterialTheme.colorScheme.error,
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)
                            )
                        }
                        Row(
                            Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.Bottom
                        ) {
                            OutlinedTextField(
                                value = input,
                                onValueChange = { input = it },
                                modifier = Modifier.weight(1f),
                                enabled = !sending,
                                placeholder = { Text(stringResource(R.string.secret_chat_input_hint)) },
                                maxLines = 5,
                                shape = RoundedCornerShape(16.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            FilledIconButton(
                                onClick = { sendMessage() },
                                enabled = !sending && input.isNotBlank(),
                                modifier = Modifier.size(52.dp)
                            ) {
                                Icon(
                                    Icons.Default.Send,
                                    contentDescription = stringResource(R.string.secret_chat_send)
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showSettings) {
        AlertDialog(
            onDismissRequest = { showSettings = false },
            title = { Text(stringResource(R.string.secret_chat_settings)) },
            text = {
                Column(
                    Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    ApiKeyFields(
                        apiKey = draftKey,
                        onApiKeyChange = { draftKey = it },
                        model = draftModel,
                        onModelChange = { draftModel = it }
                    )
                    TextButton(onClick = { showChangePassword = true }) {
                        Text(stringResource(R.string.secret_chat_change_password))
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val key = draftKey.trim()
                        SecretStore.setApiKey(key, context)
                        SecretStore.setModel(draftModel, context)
                        apiKey = key
                        model = draftModel
                        errorText = null
                        showSettings = false
                    },
                    enabled = draftKey.trim().isNotEmpty()
                ) {
                    Text(stringResource(R.string.secret_chat_save))
                }
            },
            dismissButton = {
                TextButton(onClick = { showSettings = false }) {
                    Text(stringResource(R.string.transfer_cancel))
                }
            }
        )
    }

    if (showChangePassword) {
        ChangePasswordDialog(
            onDismiss = { showChangePassword = false }
        )
    }

    if (showClearConfirm) {
        AlertDialog(
            onDismissRequest = { showClearConfirm = false },
            title = { Text(stringResource(R.string.secret_chat_clear)) },
            text = { Text(stringResource(R.string.secret_chat_clear_confirm)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        messages.clear()
                        errorText = null
                        SecretStore.clearHistory(context)
                        showClearConfirm = false
                    }
                ) {
                    Text(stringResource(R.string.secret_chat_clear_yes))
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearConfirm = false }) {
                    Text(stringResource(R.string.transfer_cancel))
                }
            }
        )
    }
}

@Composable
private fun ApiKeyFields(
    apiKey: String,
    onApiKeyChange: (String) -> Unit,
    model: String,
    onModelChange: (String) -> Unit
) {
    var visible by remember { mutableStateOf(false) }
    OutlinedTextField(
        value = apiKey,
        onValueChange = onApiKeyChange,
        modifier = Modifier.fillMaxWidth(),
        singleLine = true,
        label = { Text(stringResource(R.string.secret_chat_api_key_title)) },
        placeholder = { Text("sk-...") },
        visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
        trailingIcon = {
            IconButton(onClick = { visible = !visible }) {
                Icon(
                    if (visible) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                    contentDescription = null
                )
            }
        }
    )
    Text(
        stringResource(R.string.secret_chat_api_key_subtitle),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
    Text(
        stringResource(R.string.secret_chat_model),
        style = MaterialTheme.typography.labelLarge
    )
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        FilterChip(
            selected = model == SecretStore.MODEL_CHAT,
            onClick = { onModelChange(SecretStore.MODEL_CHAT) },
            label = { Text(SecretStore.MODEL_CHAT) }
        )
        FilterChip(
            selected = model == SecretStore.MODEL_REASONER,
            onClick = { onModelChange(SecretStore.MODEL_REASONER) },
            label = { Text(SecretStore.MODEL_REASONER) }
        )
    }
}

@Composable
private fun KeySetupContent(
    modifier: Modifier,
    apiKey: String,
    model: String,
    onApiKeyChange: (String) -> Unit,
    onModelChange: (String) -> Unit,
    buttonText: String,
    onConfirm: () -> Unit
) {
    Column(
        modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            stringResource(R.string.secret_chat_setup_title),
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold
        )
        Text(
            stringResource(R.string.secret_chat_setup_text),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        ApiKeyFields(
            apiKey = apiKey,
            onApiKeyChange = onApiKeyChange,
            model = model,
            onModelChange = onModelChange
        )
        Button(
            onClick = onConfirm,
            enabled = apiKey.trim().isNotEmpty(),
            modifier = Modifier.fillMaxWidth().height(48.dp)
        ) {
            Text(buttonText)
        }
    }
}

@Composable
private fun ChangePasswordDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current
    var password by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    val shortError = stringResource(R.string.secret_password_short)
    val mismatchError = stringResource(R.string.secret_password_mismatch)

    fun submit() {
        when {
            password.length < SecretStore.MIN_PASSWORD_LENGTH -> error = shortError
            password != confirm -> error = mismatchError
            else -> {
                SecretStore.setPassword(password, context)
                onDismiss()
            }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.secret_chat_change_password)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = password,
                    onValueChange = {
                        password = it
                        error = null
                    },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = { Text(stringResource(R.string.secret_chat_new_password)) },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password)
                )
                OutlinedTextField(
                    value = confirm,
                    onValueChange = {
                        confirm = it
                        error = null
                    },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = { Text(stringResource(R.string.secret_password_confirm_hint)) },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Password,
                        imeAction = ImeAction.Done
                    ),
                    keyboardActions = KeyboardActions(onDone = { submit() })
                )
                error?.let {
                    Text(
                        it,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { submit() },
                enabled = password.isNotEmpty() && confirm.isNotEmpty()
            ) {
                Text(stringResource(R.string.secret_password_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.transfer_cancel))
            }
        }
    )
}

@Composable
private fun ChatBubble(message: ChatMessage) {
    val isUser = message.role == "user"
    val bubbleColor = if (isUser) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.surfaceContainerHigh
    }
    val textColor = if (isUser) {
        MaterialTheme.colorScheme.onPrimary
    } else {
        MaterialTheme.colorScheme.onSurface
    }
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start
    ) {
        Surface(
            color = bubbleColor,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.widthIn(max = 300.dp)
        ) {
            SelectionContainer {
                Text(
                    text = message.content,
                    color = textColor,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                )
            }
        }
    }
}

@Composable
private fun TypingBubble() {
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.Start
    ) {
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            shape = RoundedCornerShape(16.dp)
        ) {
            Row(
                Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                CircularProgressIndicator(
                    modifier = Modifier.size(16.dp),
                    strokeWidth = 2.dp
                )
                Text(
                    stringResource(R.string.secret_chat_thinking),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
