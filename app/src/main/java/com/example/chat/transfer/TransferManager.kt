package com.example.chat.transfer

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.media.MediaScannerConnection
import android.net.Uri
import android.net.wifi.WifiManager
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.example.chat.MainActivity
import com.example.chat.R
import com.example.chat.Track
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.HttpURLConnection
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketTimeoutException
import java.net.URL
import java.net.URLDecoder
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.util.UUID
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Встроенный обмен треками между BADPLAYER на телефоне и ПК.
 * Свой простой протокол: UDP-автопоиск + HTTP-приём/отправка файлов.
 */
data class TransferDevice(
    val id: String,
    val name: String,
    val platform: String,
    val host: String,
    val port: Int
)

data class TransferSendResult(
    val sent: Int,
    val failed: Int,
    val errors: List<String>
)

/** Входящая передача, которую отправитель анонсировал до загрузки файлов. */
data class IncomingTransfer(
    val token: String,
    val senderName: String,
    val files: List<String>
)

object TransferManager {
    private const val TAG = "BADPLAYER"
    private const val APP_ID = "BADPLAYER"
    private const val VERSION = 1

    const val HTTP_PORT = 53991
    const val DISCOVERY_PORT = 53992

    private const val CHANNEL_ID = "transfer_incoming"
    private const val RECEIVED_NOTIFICATION_ID = 0x4F00
    private const val INCOMING_TIMEOUT_MS = 120_000L
    private const val ACCEPTED_TOKEN_TTL_MS = 10 * 60_000L

    private class PendingIncoming(val info: IncomingTransfer) {
        val latch = CountDownLatch(1)
        @Volatile var accepted = false
        @Volatile var responded = false
    }

    val devices = mutableStateListOf<TransferDevice>()
    var receivingEnabled by mutableStateOf(true)
        private set
    var serverRunning by mutableStateOf(false)
        private set
    var serverError by mutableStateOf<String?>(null)
        private set
    var receivedCount by mutableStateOf(0)
        private set
    var lastReceived by mutableStateOf<String?>(null)
        private set

    /** Запрос на входящую передачу для показа диалога «Принять / Отклонить». */
    var pendingIncoming by mutableStateOf<IncomingTransfer?>(null)
        private set

    @Volatile
    private var receivingValue = true

    private val pendingLock = Any()
    private val pendingRequests = LinkedHashMap<String, PendingIncoming>()
    private val acceptedTokens = HashMap<String, Long>()

    private val running = AtomicBoolean(false)
    private val mainHandler = Handler(Looper.getMainLooper())
    private val seenAt = HashMap<String, Long>()

    private var appContext: Context? = null
    private var onFileReceived: ((String) -> Unit)? = null
    private var httpServer: ServerSocket? = null
    private var discoverySocket: DatagramSocket? = null
    private var httpThread: Thread? = null
    private var discoveryThread: Thread? = null
    private var multicastLock: WifiManager.MulticastLock? = null
    private var deviceId = ""
    private var deviceName = ""

    @Synchronized
    fun start(context: Context, onFileReceived: (String) -> Unit = {}) {
        this.onFileReceived = onFileReceived
        if (running.get()) return
        val ctx = context.applicationContext
        appContext = ctx
        deviceId = getDeviceId(ctx)
        deviceName = buildDeviceName()
        ensureNotificationChannel(ctx)
        running.set(true)
        serverError = null

        try {
            val server = ServerSocket()
            server.reuseAddress = true
            server.bind(InetSocketAddress(HTTP_PORT))
            httpServer = server
            serverRunning = true
            httpThread = Thread({ runHttpServer(server) }, "badplayer-transfer-http").apply {
                isDaemon = true
                start()
            }
        } catch (e: Exception) {
            serverRunning = false
            serverError = e.message ?: "Не удалось запустить приём"
            Log.w(TAG, "transfer http start failed", e)
        }

        try {
            acquireMulticastLock(ctx)
            val socket = DatagramSocket(null)
            socket.reuseAddress = true
            socket.bind(InetSocketAddress(DISCOVERY_PORT))
            socket.broadcast = true
            socket.soTimeout = 1000
            discoverySocket = socket
            discoveryThread = Thread({ runDiscovery(socket) }, "badplayer-transfer-discovery").apply {
                isDaemon = true
                start()
            }
        } catch (e: Exception) {
            Log.w(TAG, "transfer discovery start failed", e)
        }
    }

    @Synchronized
    fun stop() {
        running.set(false)
        val ctx = appContext
        val dropped = synchronized(pendingLock) {
            val list = pendingRequests.values.toList()
            pendingRequests.clear()
            acceptedTokens.clear()
            list
        }
        for (pending in dropped) {
            pending.accepted = false
            pending.responded = true
            pending.latch.countDown()
            ctx?.let { cancelIncomingNotification(it, pending.info.token) }
        }
        try { httpServer?.close() } catch (_: Exception) {}
        try { discoverySocket?.close() } catch (_: Exception) {}
        httpServer = null
        discoverySocket = null
        httpThread = null
        discoveryThread = null
        serverRunning = false
        releaseMulticastLock()
        seenAt.clear()
        appContext = null
        mainHandler.post {
            pendingIncoming = null
            devices.clear()
        }
    }

    /**
     * Ответ пользователя на входящую передачу (из диалога или из кнопки уведомления).
     * Отправляет решение ожидающему HTTP-запросу отправителя.
     */
    fun respondToRequest(token: String, accept: Boolean) {
        val pending = synchronized(pendingLock) { pendingRequests[token] } ?: return
        if (pending.responded) return
        pending.accepted = accept
        pending.responded = true
        pending.latch.countDown()
        appContext?.let { cancelIncomingNotification(it, token) }
        mainHandler.post { publishPending() }
    }

    private fun publishPending() {
        pendingIncoming = synchronized(pendingLock) {
            pendingRequests.values.firstOrNull { !it.responded }?.info
        }
    }

    fun setReceiving(enabled: Boolean) {
        receivingEnabled = enabled
        receivingValue = enabled
    }

    // ===== Уведомления о входящей передаче (в духе LocalSend) =====

    private fun ensureNotificationChannel(ctx: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            if (manager.getNotificationChannel(CHANNEL_ID) == null) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    ctx.getString(R.string.transfer_channel_name),
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = ctx.getString(R.string.transfer_channel_name)
                    lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                }
                manager.createNotificationChannel(channel)
            }
        }
    }

    private fun notificationId(token: String): Int = 0x5450 + (token.hashCode() and 0x3FFF)

    private fun pendingIntentFlags(): Int {
        var flags = PendingIntent.FLAG_UPDATE_CURRENT
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            flags = flags or PendingIntent.FLAG_IMMUTABLE
        }
        return flags
    }

    private fun contentIntent(ctx: Context, requestCode: Int): PendingIntent =
        PendingIntent.getActivity(
            ctx,
            requestCode,
            Intent(ctx, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            pendingIntentFlags()
        )

    private fun showIncomingNotification(ctx: Context, info: IncomingTransfer) {
        ensureNotificationChannel(ctx)
        val first = info.files.firstOrNull() ?: "—"
        val text = if (info.files.size > 1) {
            ctx.getString(R.string.transfer_incoming_many, info.senderName, first, info.files.size - 1)
        } else {
            ctx.getString(R.string.transfer_incoming_one, info.senderName, first)
        }
        val id = notificationId(info.token)
        fun respondIntent(accept: Boolean): PendingIntent = PendingIntent.getBroadcast(
            ctx,
            id * 2 + if (accept) 0 else 1,
            Intent(ctx, TransferActionReceiver::class.java).apply {
                action = TransferActionReceiver.ACTION_RESPOND
                putExtra(TransferActionReceiver.EXTRA_TOKEN, info.token)
                putExtra(TransferActionReceiver.EXTRA_ACCEPT, accept)
            },
            pendingIntentFlags()
        )
        val notification = NotificationCompat.Builder(ctx, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle(ctx.getString(R.string.transfer_incoming_title))
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_EVENT)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setContentIntent(contentIntent(ctx, id))
            .setAutoCancel(false)
            .addAction(0, ctx.getString(R.string.transfer_accept), respondIntent(true))
            .addAction(0, ctx.getString(R.string.transfer_decline), respondIntent(false))
            .build()
        try {
            NotificationManagerCompat.from(ctx).notify(id, notification)
        } catch (_: SecurityException) {
        }
    }

    private fun cancelIncomingNotification(ctx: Context, token: String) {
        try {
            NotificationManagerCompat.from(ctx).cancel(notificationId(token))
        } catch (_: Exception) {
        }
    }

    private fun showReceivedNotification(ctx: Context, fileName: String) {
        ensureNotificationChannel(ctx)
        val text = ctx.getString(R.string.transfer_received_text, fileName)
        val notification = NotificationCompat.Builder(ctx, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_download_done)
            .setContentTitle(ctx.getString(R.string.transfer_received_title))
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setContentIntent(contentIntent(ctx, RECEIVED_NOTIFICATION_ID))
            .setAutoCancel(true)
            .build()
        try {
            NotificationManagerCompat.from(ctx).notify(RECEIVED_NOTIFICATION_ID, notification)
        } catch (_: SecurityException) {
        }
    }

    fun buildDeviceName(): String {
        val manufacturer = Build.MANUFACTURER
            ?.takeIf { it.isNotBlank() }
            ?.replaceFirstChar { it.uppercase() }
            ?: "Android"
        val model = Build.MODEL?.takeIf { it.isNotBlank() } ?: "device"
        val name = if (model.lowercase().startsWith(manufacturer.lowercase())) model else "$manufacturer $model"
        return name.take(48)
    }

    fun myAddresses(): List<String> {
        val wifi = mutableListOf<String>()
        val other = mutableListOf<String>()
        try {
            for (network in NetworkInterface.getNetworkInterfaces()) {
                if (!network.isUp || network.isLoopback) continue
                val isWifi = network.name.startsWith("wlan", ignoreCase = true)
                for (interfaceAddress in network.interfaceAddresses) {
                    val address = interfaceAddress.address
                    if (address is Inet4Address && !address.isLoopbackAddress) {
                        val host = address.hostAddress ?: continue
                        if (isWifi) wifi.add(host) else other.add(host)
                    }
                }
            }
        } catch (_: Exception) {}
        // Для обмена по Wi-Fi показываем адрес Wi-Fi, а не мобильного интернета.
        return (if (wifi.isNotEmpty()) wifi else other).distinct()
    }

    @Synchronized
    private fun getDeviceId(ctx: Context): String {
        val prefs = ctx.getSharedPreferences("transfer", Context.MODE_PRIVATE)
        val saved = prefs.getString("device_id", null)
        if (!saved.isNullOrBlank()) return saved
        val id = UUID.randomUUID().toString()
        prefs.edit().putString("device_id", id).apply()
        return id
    }

    // ===== HTTP-приём =====

    private fun runHttpServer(server: ServerSocket) {
        while (running.get() && !server.isClosed) {
            try {
                val socket = server.accept()
                Thread({ handleConnection(socket) }, "badplayer-transfer-upload").apply {
                    isDaemon = true
                    start()
                }
            } catch (e: Exception) {
                if (running.get()) Log.w(TAG, "transfer accept failed: ${e.message}")
            }
        }
    }

    private fun handleConnection(socket: Socket) {
        socket.use { client ->
            try {
                client.soTimeout = 30000
                val input = BufferedInputStream(client.getInputStream())
                val requestLine = readAsciiLine(input) ?: return
                val parts = requestLine.split(" ")
                if (parts.size < 2) return
                val method = parts[0].uppercase()
                val target = parts[1]
                val headers = HashMap<String, String>()
                while (true) {
                    val line = readAsciiLine(input) ?: break
                    if (line.isEmpty()) break
                    val separator = line.indexOf(':')
                    if (separator > 0) {
                        headers[line.substring(0, separator).trim().lowercase()] =
                            line.substring(separator + 1).trim()
                    }
                }
                val output = client.getOutputStream()
                val path = target.substringBefore('?')
                val query = parseQuery(target.substringAfter('?', ""))
                when {
                    method == "GET" && path == "/api/info" ->
                        respondJson(output, 200, infoJson().toString())
                    method == "POST" && path == "/api/prepare-upload" ->
                        handlePrepareUpload(input, output, headers)
                    method == "POST" && path == "/api/upload" ->
                        handleUpload(input, output, query, headers)
                    method == "GET" && path == "/" ->
                        respondText(output, 200, "BADPLAYER transfer server")
                    method == "OPTIONS" ->
                        respondText(output, 204, "")
                    else ->
                        respondJson(output, 404, JSONObject().put("ok", false).put("error", "not_found").toString())
                }
            } catch (e: Exception) {
                Log.w(TAG, "transfer connection failed: ${e.message}")
            }
        }
    }

    /**
     * Анонс передачи: отправитель сообщает имена файлов, получатель видит
     * уведомление и диалог «Принять / Отклонить». Ответ отправляется только
     * после решения пользователя (или по таймауту).
     */
    private fun handlePrepareUpload(
        input: InputStream,
        output: OutputStream,
        headers: Map<String, String>
    ) {
        val ctx = appContext
        if (ctx == null) {
            respondJson(output, 500, JSONObject().put("ok", false).put("error", "not_ready").toString())
            return
        }
        if (!receivingValue) {
            respondJson(output, 403, JSONObject().put("ok", false).put("error", "receiving_disabled").toString())
            return
        }
        val json = try {
            JSONObject(readBody(input, headers, 65536))
        } catch (_: Exception) {
            respondJson(output, 400, JSONObject().put("ok", false).put("error", "bad_request").toString())
            return
        }
        val filesArray = json.optJSONArray("files")
        val names = if (filesArray != null) {
            (0 until minOf(filesArray.length(), 100)).mapNotNull { index ->
                filesArray.optString(index).takeIf { it.isNotBlank() }?.let { safeFileName(it) }
            }
        } else {
            emptyList()
        }
        if (names.isEmpty()) {
            respondJson(output, 400, JSONObject().put("ok", false).put("error", "no_files").toString())
            return
        }
        val sender = json.optString("sender").takeIf { it.isNotBlank() }?.take(64) ?: "Устройство"
        val token = UUID.randomUUID().toString()
        val info = IncomingTransfer(token = token, senderName = sender, files = names)
        val pending = PendingIncoming(info)
        synchronized(pendingLock) { pendingRequests[token] = pending }
        mainHandler.post { publishPending() }
        showIncomingNotification(ctx, info)

        val decided = try {
            pending.latch.await(INCOMING_TIMEOUT_MS, TimeUnit.MILLISECONDS)
        } catch (_: InterruptedException) {
            false
        }
        val accepted = decided && pending.accepted
        val timedOut = !pending.responded
        synchronized(pendingLock) {
            pendingRequests.remove(token)
            if (accepted) {
                pruneAcceptedTokens()
                acceptedTokens[token] = System.currentTimeMillis()
            }
        }
        cancelIncomingNotification(ctx, token)
        mainHandler.post { publishPending() }
        when {
            accepted -> respondJson(
                output,
                200,
                JSONObject().put("ok", true).put("token", token).toString()
            )
            timedOut -> respondJson(
                output,
                408,
                JSONObject().put("ok", false).put("error", "timeout").toString()
            )
            else -> respondJson(
                output,
                403,
                JSONObject().put("ok", false).put("error", "declined").toString()
            )
        }
    }

    private fun readBody(input: InputStream, headers: Map<String, String>, maxBytes: Int): String {
        val length = headers["content-length"]?.toLongOrNull() ?: 0L
        if (length <= 0L) return ""
        if (length > maxBytes) throw IOException("Слишком большое тело запроса")
        val buffer = ByteArray(length.toInt())
        var offset = 0
        while (offset < buffer.size) {
            val read = input.read(buffer, offset, buffer.size - offset)
            if (read < 0) throw IOException("Соединение прервано")
            offset += read
        }
        return String(buffer, StandardCharsets.UTF_8)
    }

    private fun pruneAcceptedTokens() {
        val cutoff = System.currentTimeMillis() - ACCEPTED_TOKEN_TTL_MS
        val iterator = acceptedTokens.entries.iterator()
        while (iterator.hasNext()) {
            if (iterator.next().value < cutoff) iterator.remove()
        }
    }

    private fun handleUpload(
        input: InputStream,
        output: OutputStream,
        query: Map<String, String>,
        headers: Map<String, String>
    ) {
        if (!receivingValue) {
            respondJson(output, 403, JSONObject().put("ok", false).put("error", "receiving_disabled").toString())
            return
        }
        // Новые отправители присылают токен, выданный после «Принять».
        // Без токена оставляем старый прямой приём (совместимость с ПК-версией).
        val token = query["token"]
        if (!token.isNullOrBlank()) {
            val allowed = synchronized(pendingLock) {
                pruneAcceptedTokens()
                acceptedTokens.containsKey(token)
            }
            if (!allowed) {
                respondJson(output, 403, JSONObject().put("ok", false).put("error", "not_accepted").toString())
                return
            }
        }
        val ctx = appContext ?: throw IOException("Нет контекста приложения")
        val name = safeFileName(query["name"] ?: "track-${System.currentTimeMillis()}.mp3")
        val saved = try {
            saveIncoming(ctx, name, input, headers)
        } catch (e: Exception) {
            Log.w(TAG, "transfer save failed", e)
            respondJson(output, 500, JSONObject().put("ok", false).put("error", e.message ?: "save_failed").toString())
            return
        }
        respondJson(
            output,
            200,
            JSONObject()
                .put("ok", true)
                .put("fileName", saved.first)
                .put("size", saved.second)
                .toString()
        )
        mainHandler.post {
            receivedCount += 1
            lastReceived = saved.first
            showReceivedNotification(ctx, saved.first)
            onFileReceived?.invoke(saved.first)
        }
    }

    private fun infoJson(): JSONObject = JSONObject().apply {
        put("app", APP_ID)
        put("id", deviceId)
        put("name", deviceName)
        put("platform", "android")
        put("port", HTTP_PORT)
        put("version", VERSION)
        put("receiving", receivingValue)
    }

    private fun parseQuery(query: String): Map<String, String> {
        if (query.isBlank()) return emptyMap()
        return query.split('&').mapNotNull { part ->
            val separator = part.indexOf('=')
            if (separator < 0) null
            else URLDecoder.decode(part.substring(0, separator), "UTF-8") to
                URLDecoder.decode(part.substring(separator + 1), "UTF-8")
        }.toMap()
    }

    private fun saveIncoming(
        ctx: Context,
        fileName: String,
        input: InputStream,
        headers: Map<String, String>
    ): Pair<String, Long> {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
                put(MediaStore.MediaColumns.MIME_TYPE, mimeTypeFor(fileName))
                put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_MUSIC + "/BADPLAYER")
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            }
            val resolver = ctx.contentResolver
            val uri = resolver.insert(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, values)
                ?: throw IOException("MediaStore отклонил файл")
            var size = 0L
            try {
                resolver.openOutputStream(uri)?.use { stream ->
                    size = copyBody(input, headers, stream)
                } ?: throw IOException("Нет доступа к хранилищу")
                val ready = ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }
                resolver.update(uri, ready, null, null)
                return fileName to size
            } catch (e: Exception) {
                try { resolver.delete(uri, null, null) } catch (_: Exception) {}
                throw e
            }
        }

        @Suppress("DEPRECATION")
        val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MUSIC), "BADPLAYER")
        if (!dir.exists() && !dir.mkdirs()) throw IOException("Не удалось создать папку Music/BADPLAYER")
        val target = uniqueFile(dir, fileName)
        var size = 0L
        FileOutputStream(target).use { stream ->
            size = copyBody(input, headers, stream)
        }
        MediaScannerConnection.scanFile(ctx, arrayOf(target.absolutePath), null, null)
        return target.name to size
    }

    private fun uniqueFile(dir: File, name: String): File {
        val extension = name.substringAfterLast('.', "")
        val stem = if (extension.isEmpty()) name else name.dropLast(extension.length + 1)
        var candidate = File(dir, name)
        var index = 1
        while (candidate.exists()) {
            candidate = File(dir, if (extension.isEmpty()) "$stem ($index)" else "$stem ($index).$extension")
            index += 1
        }
        return candidate
    }

    private fun copyBody(input: InputStream, headers: Map<String, String>, output: OutputStream): Long {
        val chunked = headers["transfer-encoding"]?.contains("chunked", ignoreCase = true) == true
        if (chunked) {
            var total = 0L
            while (true) {
                val line = readAsciiLine(input) ?: break
                val size = line.substringBefore(';').trim().toLongOrNull(16) ?: break
                if (size == 0L) {
                    while (true) {
                        val trailer = readAsciiLine(input) ?: break
                        if (trailer.isEmpty()) break
                    }
                    break
                }
                total += copyExact(input, output, size)
                readAsciiLine(input)
            }
            return total
        }
        val length = headers["content-length"]?.toLongOrNull()
        if (length != null && length >= 0) return copyExact(input, output, length)
        return input.copyTo(output, 64 * 1024)
    }

    private fun copyExact(input: InputStream, output: OutputStream, length: Long): Long {
        var remaining = length
        val buffer = ByteArray(64 * 1024)
        while (remaining > 0) {
            val read = input.read(buffer, 0, minOf(buffer.size.toLong(), remaining).toInt())
            if (read < 0) throw IOException("Соединение прервано")
            output.write(buffer, 0, read)
            remaining -= read
        }
        return length
    }

    private fun readAsciiLine(input: InputStream): String? {
        val buffer = ByteArrayOutputStream()
        while (true) {
            val value = input.read()
            if (value < 0) {
                return if (buffer.size() == 0) null else buffer.toByteArray().toString(Charsets.ISO_8859_1)
            }
            if (value == '\n'.code) break
            if (value != '\r'.code) buffer.write(value)
        }
        return buffer.toByteArray().toString(Charsets.ISO_8859_1)
    }

    private fun respondJson(output: OutputStream, code: Int, body: String) {
        respond(output, code, body, "application/json; charset=utf-8")
    }

    private fun respondText(output: OutputStream, code: Int, body: String) {
        respond(output, code, body, "text/plain; charset=utf-8")
    }

    private fun respond(output: OutputStream, code: Int, body: String, contentType: String) {
        val bytes = body.toByteArray(StandardCharsets.UTF_8)
        val status = when (code) {
            200 -> "OK"
            204 -> "No Content"
            400 -> "Bad Request"
            403 -> "Forbidden"
            404 -> "Not Found"
            408 -> "Request Timeout"
            409 -> "Conflict"
            500 -> "Internal Server Error"
            else -> "OK"
        }
        val header = "HTTP/1.1 $code $status\r\n" +
            "Content-Type: $contentType\r\n" +
            "Content-Length: ${bytes.size}\r\n" +
            "Connection: close\r\n" +
            "Access-Control-Allow-Origin: *\r\n" +
            "\r\n"
        output.write(header.toByteArray(StandardCharsets.US_ASCII))
        if (code != 204) output.write(bytes)
        output.flush()
    }

    // ===== Автопоиск устройств =====

    private fun runDiscovery(socket: DatagramSocket) {
        val buffer = ByteArray(4096)
        var lastAnnounce = 0L
        while (running.get() && !socket.isClosed) {
            val now = System.currentTimeMillis()
            if (now - lastAnnounce >= 3000L) {
                announce(socket)
                lastAnnounce = now
                pruneDevices(now)
            }
            try {
                val packet = DatagramPacket(buffer, buffer.size)
                socket.receive(packet)
                handleAnnouncement(socket, packet)
            } catch (_: SocketTimeoutException) {
            } catch (e: Exception) {
                if (running.get()) Log.w(TAG, "transfer discovery failed: ${e.message}")
            }
        }
    }

    private fun announce(socket: DatagramSocket) {
        val payload = JSONObject().apply {
            put("app", APP_ID)
            put("id", deviceId)
            put("name", deviceName)
            put("platform", "android")
            put("port", HTTP_PORT)
            put("version", VERSION)
        }.toString().toByteArray(StandardCharsets.UTF_8)
        for (address in broadcastAddresses()) {
            try {
                socket.send(DatagramPacket(payload, payload.size, InetAddress.getByName(address), DISCOVERY_PORT))
            } catch (_: Exception) {}
        }
    }

    private fun broadcastAddresses(): Set<String> {
        val result = LinkedHashSet<String>()
        result.add("255.255.255.255")
        try {
            for (network in NetworkInterface.getNetworkInterfaces()) {
                if (!network.isUp || network.isLoopback) continue
                for (interfaceAddress in network.interfaceAddresses) {
                    val address = interfaceAddress.address
                    if (address is Inet4Address && !address.isLoopbackAddress) {
                        interfaceAddress.broadcast?.hostAddress?.let { result.add(it) }
                    }
                }
            }
        } catch (_: Exception) {}
        return result
    }

    private fun handleAnnouncement(socket: DatagramSocket, packet: DatagramPacket) {
        val text = String(packet.data, 0, packet.length, StandardCharsets.UTF_8)
        val json = try { JSONObject(text) } catch (_: Exception) { return }
        if (json.optString("app") != APP_ID) return
        val id = json.optString("id")
        if (id.isBlank() || id == deviceId) return
        val host = packet.address?.hostAddress ?: return
        val device = TransferDevice(
            id = id,
            name = json.optString("name", "Устройство").take(64),
            platform = json.optString("platform", ""),
            host = host,
            port = json.optInt("port", HTTP_PORT)
        )
        seenAt[id] = System.currentTimeMillis()
        mainHandler.post {
            val index = devices.indexOfFirst { it.id == id }
            if (index >= 0) {
                if (devices[index] != device) devices[index] = device
            } else {
                devices.add(device)
            }
        }
        try {
            val reply = infoJson().toString().toByteArray(StandardCharsets.UTF_8)
            socket.send(DatagramPacket(reply, reply.size, packet.address, DISCOVERY_PORT))
        } catch (_: Exception) {}
    }

    private fun pruneDevices(now: Long) {
        val cutoff = now - 12500L
        val stale = seenAt.filterValues { it < cutoff }.keys.toList()
        if (stale.isEmpty()) return
        for (id in stale) seenAt.remove(id)
        mainHandler.post {
            devices.removeAll { it.id in stale }
        }
    }

    private fun acquireMulticastLock(ctx: Context) {
        try {
            val wifi = ctx.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
            val lock = wifi.createMulticastLock("badplayer-transfer")
            lock.setReferenceCounted(false)
            lock.acquire()
            multicastLock = lock
        } catch (_: Exception) {}
    }

    private fun releaseMulticastLock() {
        try { multicastLock?.release() } catch (_: Exception) {}
        multicastLock = null
    }

    // ===== Отправка =====

    suspend fun sendTracks(
        tracks: List<Track>,
        target: TransferDevice,
        onProgress: (Int, Int, String) -> Unit = { _, _, _ -> }
    ): TransferSendResult = withContext(Dispatchers.IO) {
        val ctx = appContext ?: return@withContext TransferSendResult(
            0,
            tracks.size,
            listOf("Приложение не готово к передаче")
        )
        if (tracks.isEmpty()) return@withContext TransferSendResult(0, 0, emptyList())
        // Сначала спрашиваем получателя: он увидит уведомление и диалог принятия.
        // Старые версии (например ПК-плеер) такого запроса не знают — для них
        // отправляем напрямую, как раньше.
        val token = try {
            prepareUpload(ctx, target, tracks.map { outgoingFileName(ctx, it) })
        } catch (e: Exception) {
            return@withContext TransferSendResult(
                0,
                tracks.size,
                listOf(e.message ?: ctx.getString(R.string.transfer_err_prepare))
            )
        }
        var sent = 0
        val errors = mutableListOf<String>()
        for ((index, track) in tracks.withIndex()) {
            withContext(Dispatchers.Main) {
                onProgress(index + 1, tracks.size, track.name)
            }
            try {
                sendOne(ctx, track, target, token)
                sent += 1
            } catch (e: Exception) {
                errors.add("${track.name}: ${e.message ?: "ошибка"}")
            }
        }
        TransferSendResult(sent, tracks.size - sent, errors)
    }

    private fun outgoingFileName(ctx: Context, track: Track): String {
        val uri = Uri.parse(track.url)
        return track.fileName.ifBlank { track.name + guessExtension(ctx, uri) }
    }

    /** Возвращает токен подтверждённой передачи или null для старого получателя без /api/prepare-upload. */
    private fun prepareUpload(ctx: Context, target: TransferDevice, names: List<String>): String? {
        val body = JSONObject().apply {
            put("sender", deviceName.ifBlank { buildDeviceName() })
            put("platform", "android")
            put("files", JSONArray(names))
        }.toString().toByteArray(StandardCharsets.UTF_8)
        val connection = URL("http://${target.host}:${target.port}/api/prepare-upload")
            .openConnection() as HttpURLConnection
        try {
            connection.requestMethod = "POST"
            connection.connectTimeout = 8000
            // Ждём, пока получатель нажмёт «Принять» или «Отклонить».
            connection.readTimeout = 135_000
            connection.doOutput = true
            connection.setRequestProperty("Content-Type", "application/json; charset=utf-8")
            connection.setRequestProperty("Connection", "close")
            connection.setFixedLengthStreamingMode(body.size)
            connection.connect()
            connection.outputStream.use { it.write(body) }
            val code = connection.responseCode
            val text = try {
                val stream = if (code in 200..299) connection.inputStream else connection.errorStream
                stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
            } catch (_: Exception) {
                null
            }.orEmpty()
            val json = try { JSONObject(text) } catch (_: Exception) { JSONObject() }
            if (code in 200..299 && json.optBoolean("ok", false)) {
                val token = json.optString("token")
                if (token.isNotBlank()) return token
            }
            // Получатель старой версии: эндпоинта нет — шлём напрямую без токена.
            if (code == 404 || code == 405 || code == 501) return null
            val error = json.optString("error")
            val message = when (error) {
                "receiving_disabled" -> ctx.getString(R.string.transfer_err_receiving_disabled)
                "declined" -> ctx.getString(R.string.transfer_err_declined)
                "timeout" -> ctx.getString(R.string.transfer_err_timeout)
                "busy" -> ctx.getString(R.string.transfer_err_busy)
                "not_ready" -> ctx.getString(R.string.transfer_err_not_ready)
                else -> ctx.getString(R.string.transfer_err_prepare) +
                    " (HTTP $code" + (if (error.isNotBlank()) ", $error" else "") + ")"
            }
            throw IOException(message)
        } finally {
            connection.disconnect()
        }
    }

    private fun sendOne(ctx: Context, track: Track, target: TransferDevice, token: String?) {
        val uri = Uri.parse(track.url)
        val name = outgoingFileName(ctx, track)
        val encoded = URLEncoder.encode(name, "UTF-8")
        val tokenPart = if (token.isNullOrBlank()) "" else "&token=${URLEncoder.encode(token, "UTF-8")}"
        val connection = URL("http://${target.host}:${target.port}/api/upload?name=$encoded$tokenPart")
            .openConnection() as HttpURLConnection
        try {
            connection.requestMethod = "POST"
            connection.connectTimeout = 8000
            connection.readTimeout = 30000
            connection.doOutput = true
            connection.setRequestProperty("Content-Type", "application/octet-stream")
            connection.setRequestProperty("Connection", "close")
            val size = querySize(ctx, uri)
            if (size > 0) connection.setFixedLengthStreamingMode(size)
            else connection.setChunkedStreamingMode(64 * 1024)
            connection.connect()
            val input = ctx.contentResolver.openInputStream(uri)
                ?: throw IOException("Не удалось открыть файл")
            input.use { source ->
                connection.outputStream.use { output ->
                    source.copyTo(output, 64 * 1024)
                }
            }
            val code = connection.responseCode
            if (code !in 200..299) {
                val errorText = try {
                    connection.errorStream?.bufferedReader()?.use { it.readText() }
                } catch (_: Exception) {
                    null
                }
                throw IOException(
                    "HTTP $code" + if (!errorText.isNullOrBlank()) ": ${errorText.take(160)}" else ""
                )
            }
        } finally {
            connection.disconnect()
        }
    }

    private fun querySize(ctx: Context, uri: Uri): Long {
        return try {
            ctx.contentResolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getLong(0) else 0L
            } ?: 0L
        } catch (_: Exception) {
            0L
        }
    }

    private fun guessExtension(ctx: Context, uri: Uri): String {
        return when (ctx.contentResolver.getType(uri)?.lowercase()) {
            "audio/mpeg" -> ".mp3"
            "audio/mp4", "audio/m4a" -> ".m4a"
            "audio/aac" -> ".aac"
            "audio/wav", "audio/x-wav" -> ".wav"
            "audio/flac", "audio/x-flac" -> ".flac"
            "audio/ogg" -> ".ogg"
            "audio/opus" -> ".opus"
            "audio/webm" -> ".webm"
            else -> ".mp3"
        }
    }

    private fun mimeTypeFor(name: String): String = when (name.substringAfterLast('.', "").lowercase()) {
        "mp3" -> "audio/mpeg"
        "m4a" -> "audio/mp4"
        "aac" -> "audio/aac"
        "wav" -> "audio/wav"
        "flac" -> "audio/flac"
        "ogg", "oga" -> "audio/ogg"
        "opus" -> "audio/opus"
        "webm" -> "audio/webm"
        else -> "audio/mpeg"
    }

    private fun safeFileName(raw: String): String {
        var name = raw
            .substringAfterLast('/')
            .substringAfterLast('\\')
            .replace(Regex("""[\u0000-\u001f<>:"/\\|?*]"""), "_")
            .trim()
            .trimStart('.')
        if (name.isBlank()) name = "track-${System.currentTimeMillis()}.mp3"
        if (name.length > 160) {
            val dot = name.lastIndexOf('.')
            val extension = if (dot > 0) name.substring(dot).take(10) else ""
            name = name.take(150) + extension
        }
        return name
    }
}
