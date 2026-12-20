package com.example.chat.ui

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Computer
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.chat.R
import com.example.chat.Track
import com.example.chat.transfer.IncomingTransfer
import com.example.chat.transfer.TransferDevice
import com.example.chat.transfer.TransferManager
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TransferScreen(tracks: List<Track>, onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val devices = TransferManager.devices

    var selectedTarget by remember { mutableStateOf<TransferDevice?>(null) }
    var manualTarget by remember { mutableStateOf<TransferDevice?>(null) }
    var manualHost by remember { mutableStateOf("") }
    var selected by remember { mutableStateOf(setOf<String>()) }
    var sending by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf<String?>(null) }
    var statusError by remember { mutableStateOf(false) }

    val addresses = remember { TransferManager.myAddresses() }

    LaunchedEffect(devices.size) {
        if (selectedTarget == null && devices.isNotEmpty()) selectedTarget = devices.first()
    }

    val allDevices = buildList {
        addAll(devices)
        manualTarget?.let { manual ->
            if (devices.none { it.id == manual.id }) add(manual)
        }
    }

    fun addManualDevice() {
        val input = manualHost.trim().replace(Regex("^https?://", RegexOption.IGNORE_CASE), "")
        if (input.isBlank()) return
        val parts = input.split(':', limit = 2)
        val host = parts[0].trim()
        val port = parts.getOrNull(1)?.toIntOrNull() ?: TransferManager.HTTP_PORT
        if (host.isBlank() || port !in 1..65535) {
            status = context.getString(R.string.transfer_bad_address)
            statusError = true
            return
        }
        val manual = TransferDevice(
            id = "manual-$host-$port",
            name = context.getString(R.string.transfer_manual_name),
            platform = "manual",
            host = host,
            port = port
        )
        manualTarget = manual
        selectedTarget = manual
        manualHost = ""
        status = null
        statusError = false
    }

    fun toggleTrack(track: Track) {
        selected = if (track.url in selected) selected - track.url else selected + track.url
    }

    fun sendSelected() {
        val target = selectedTarget
        if (target == null) {
            status = context.getString(R.string.transfer_no_target)
            statusError = true
            return
        }
        val chosen = tracks.filter { it.url in selected }
        if (chosen.isEmpty()) return
        sending = true
        status = context.getString(R.string.transfer_waiting_accept)
        statusError = false
        scope.launch {
            val result = TransferManager.sendTracks(chosen, target) { index, total, name ->
                status = context.getString(R.string.transfer_sending, index, total, name)
                statusError = false
            }
            var text = context.getString(R.string.transfer_sent, result.sent, chosen.size)
            if (result.failed > 0) {
                text += " · " + context.getString(R.string.transfer_failed, result.failed)
                result.errors.firstOrNull()?.let { text += "\n$it" }
            }
            status = text
            statusError = result.failed > 0
            if (result.sent > 0) {
                val sentUrls = chosen.map { it.url }.toSet()
                selected = selected - sentUrls
            }
            sending = false
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.transfer_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.back))
                    }
                }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                Card(
                    shape = cardShape(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(Modifier.padding(16.dp)) {
                        Text(stringResource(R.string.transfer_this_device), style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.height(6.dp))
                        Text(
                            TransferManager.buildDeviceName(),
                            style = MaterialTheme.typography.bodyMedium
                        )
                        if (addresses.isEmpty()) {
                            Text(
                                stringResource(R.string.transfer_wait_network),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            Text(
                                addresses.joinToString(" · ") { "$it:${TransferManager.HTTP_PORT}" },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(Modifier.height(10.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(stringResource(R.string.transfer_receive), style = MaterialTheme.typography.bodyLarge)
                                Text(
                                    if (TransferManager.receivingEnabled && TransferManager.serverRunning) {
                                        stringResource(R.string.transfer_server_on, TransferManager.HTTP_PORT)
                                    } else {
                                        stringResource(R.string.transfer_server_off)
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (TransferManager.serverError == null) {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    } else {
                                        MaterialTheme.colorScheme.error
                                    }
                                )
                            }
                            Switch(
                                checked = TransferManager.receivingEnabled,
                                onCheckedChange = { TransferManager.setReceiving(it) }
                            )
                        }
                        TransferManager.serverError?.let { error ->
                            Text(
                                error,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                        Text(
                            stringResource(R.string.transfer_same_wifi),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            item { TransferSectionTitle(stringResource(R.string.transfer_devices)) }

            if (allDevices.isEmpty()) {
                item {
                    Text(
                        stringResource(R.string.transfer_searching),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 8.dp)
                    )
                }
            } else {
                items(allDevices, key = { it.id }) { device ->
                    TransferDeviceRow(
                        device = device,
                        selected = selectedTarget?.id == device.id,
                        onClick = { selectedTarget = device }
                    )
                }
            }

            item {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    OutlinedTextField(
                        value = manualHost,
                        onValueChange = { manualHost = it },
                        modifier = Modifier.weight(1f),
                        singleLine = true,
                        label = { Text(stringResource(R.string.transfer_manual_hint)) }
                    )
                    Button(onClick = { addManualDevice() }) {
                        Text(stringResource(R.string.transfer_add))
                    }
                }
            }

            item { TransferSectionTitle(stringResource(R.string.transfer_tracks)) }

            item {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    TextButton(onClick = { selected = tracks.map { it.url }.toSet() }) {
                        Text(stringResource(R.string.transfer_select_all))
                    }
                    TextButton(onClick = { selected = emptySet() }) {
                        Text(stringResource(R.string.transfer_clear))
                    }
                    Spacer(Modifier.weight(1f))
                    Text(
                        stringResource(R.string.transfer_selected_count, selected.size),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (tracks.isEmpty()) {
                item {
                    Text(
                        stringResource(R.string.transfer_no_tracks),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 8.dp)
                    )
                }
            } else {
                items(tracks, key = { it.url }) { track ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { toggleTrack(track) }
                            .padding(vertical = 2.dp)
                    ) {
                        Checkbox(
                            checked = track.url in selected,
                            onCheckedChange = { toggleTrack(track) }
                        )
                        Column(Modifier.weight(1f)) {
                            Text(
                                track.name,
                                style = MaterialTheme.typography.bodyLarge,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                track.artist,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            item {
                selectedTarget?.let { target ->
                    Text(
                        stringResource(R.string.transfer_target, target.name),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 8.dp)
                    )
                }
                Spacer(Modifier.height(4.dp))
                Button(
                    onClick = { sendSelected() },
                    enabled = !sending && selectedTarget != null && selected.isNotEmpty(),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(stringResource(R.string.transfer_send, selected.size))
                }
                status?.let { text ->
                    Text(
                        text,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (statusError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 8.dp, start = 4.dp)
                    )
                }
                Spacer(Modifier.height(20.dp))
            }
        }
    }
}

@Composable
fun incomingTransferText(request: IncomingTransfer): String {
    val first = request.files.firstOrNull() ?: "—"
    return if (request.files.size > 1) {
        stringResource(R.string.transfer_incoming_many, request.senderName, first, request.files.size - 1)
    } else {
        stringResource(R.string.transfer_incoming_one, request.senderName, first)
    }
}

/** Диалог «Вам передают трек» с кнопками «Принять / Отклонить». */
@Composable
fun IncomingTransferDialog(request: IncomingTransfer) {
    AlertDialog(
        onDismissRequest = { TransferManager.respondToRequest(request.token, false) },
        title = { Text(stringResource(R.string.transfer_incoming_title)) },
        text = {
            Column {
                Text(incomingTransferText(request), style = MaterialTheme.typography.bodyLarge)
                if (request.files.size > 1) {
                    Spacer(Modifier.height(8.dp))
                    Column(Modifier.heightIn(max = 160.dp).verticalScroll(rememberScrollState())) {
                        request.files.forEach { name ->
                            Text(
                                "• $name",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { TransferManager.respondToRequest(request.token, true) }) {
                Text(stringResource(R.string.transfer_accept))
            }
        },
        dismissButton = {
            TextButton(onClick = { TransferManager.respondToRequest(request.token, false) }) {
                Text(stringResource(R.string.transfer_decline))
            }
        }
    )
}

/** Долгое нажатие на трек: отправить его другому плееру в сети. */
@Composable
fun SendTrackDialog(track: Track, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val devices = TransferManager.devices
    var selected by remember { mutableStateOf<TransferDevice?>(null) }
    var manualHost by remember { mutableStateOf("") }
    var sending by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf<String?>(null) }
    var statusError by remember { mutableStateOf(false) }

    LaunchedEffect(devices.size) {
        if (selected == null && devices.isNotEmpty()) selected = devices.first()
    }
    val deviceIds = devices.map { it.id }
    LaunchedEffect(deviceIds) {
        if (selected != null && devices.none { it.id == selected?.id }) selected = devices.firstOrNull()
    }

    fun resolveTarget(): TransferDevice? {
        val input = manualHost.trim().replace(Regex("^https?://", RegexOption.IGNORE_CASE), "")
        if (input.isNotBlank()) {
            val parts = input.split(':', limit = 2)
            val host = parts[0].trim()
            val port = parts.getOrNull(1)?.toIntOrNull() ?: TransferManager.HTTP_PORT
            if (host.isBlank() || port !in 1..65535) return null
            return TransferDevice(
                id = "manual-$host-$port",
                name = context.getString(R.string.transfer_manual_name),
                platform = "manual",
                host = host,
                port = port
            )
        }
        return selected
    }

    AlertDialog(
        onDismissRequest = { if (!sending) onDismiss() },
        title = { Text(stringResource(R.string.transfer_send_to_title)) },
        text = {
            Column(Modifier.fillMaxWidth()) {
                Text(
                    track.name,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    artistLabel(track.artist),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(12.dp))
                Text(stringResource(R.string.transfer_send_to_hint), style = MaterialTheme.typography.labelLarge)
                Spacer(Modifier.height(6.dp))
                if (devices.isEmpty()) {
                    Text(
                        stringResource(R.string.transfer_searching),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 6.dp)
                    )
                } else {
                    Column(Modifier.heightIn(max = 180.dp).verticalScroll(rememberScrollState())) {
                        devices.forEach { device ->
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .clickable(enabled = !sending) {
                                        selected = device
                                        manualHost = ""
                                    }
                                    .padding(vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                RadioButton(
                                    selected = manualHost.isBlank() && selected?.id == device.id,
                                    onClick = {
                                        selected = device
                                        manualHost = ""
                                    },
                                    enabled = !sending
                                )
                                Spacer(Modifier.width(6.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        device.name,
                                        style = MaterialTheme.typography.bodyLarge,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        "${device.host}:${device.port}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = manualHost,
                    onValueChange = {
                        manualHost = it
                        if (it.isNotBlank()) statusError = false
                    },
                    modifier = Modifier.fillMaxWidth(),
                    enabled = !sending,
                    singleLine = true,
                    label = { Text(stringResource(R.string.transfer_manual_hint)) }
                )
                status?.let { text ->
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (statusError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = !sending && (manualHost.isNotBlank() || selected != null),
                onClick = {
                    val target = resolveTarget()
                    if (target == null) {
                        status = context.getString(R.string.transfer_bad_address)
                        statusError = true
                        return@TextButton
                    }
                    sending = true
                    status = context.getString(R.string.transfer_waiting_accept)
                    statusError = false
                    scope.launch {
                        val result = TransferManager.sendTracks(listOf(track), target) { index, total, name ->
                            status = context.getString(R.string.transfer_sending, index, total, name)
                            statusError = false
                        }
                        if (result.sent > 0 && result.failed == 0) {
                            Toast.makeText(
                                context,
                                context.getString(R.string.transfer_sent, result.sent, 1),
                                Toast.LENGTH_SHORT
                            ).show()
                            sending = false
                            onDismiss()
                        } else {
                            status = result.errors.firstOrNull()
                                ?: context.getString(R.string.transfer_failed, result.failed)
                            statusError = true
                            sending = false
                        }
                    }
                }
            ) {
                Text(stringResource(R.string.transfer_send_one))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !sending) {
                Text(stringResource(R.string.transfer_cancel))
            }
        }
    )
}

@Composable
private fun TransferSectionTitle(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 8.dp, top = 8.dp)
    )
}

@Composable
private fun TransferDeviceRow(device: TransferDevice, selected: Boolean, onClick: () -> Unit) {
    Card(
        shape = cardShape(),
        colors = CardDefaults.cardColors(
            containerColor = if (selected) {
                MaterialTheme.colorScheme.primaryContainer
            } else {
                MaterialTheme.colorScheme.surfaceContainerHigh
            }
        ),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
    ) {
        Row(
            Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                if (device.platform == "windows") Icons.Default.Computer else Icons.Default.PhoneAndroid,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    device.name,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    "${device.host}:${device.port}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            RadioButton(selected = selected, onClick = onClick)
        }
    }
}
