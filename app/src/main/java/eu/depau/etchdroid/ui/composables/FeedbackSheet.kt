package eu.depau.etchdroid.ui.composables

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.PixelCopy
import android.view.View
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Article
import androidx.compose.material.icons.outlined.BugReport
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.graphics.createBitmap
import androidx.core.graphics.scale
import androidx.core.view.drawToBitmap
import eu.depau.etchdroid.BuildConfig
import eu.depau.etchdroid.R
import eu.depau.etchdroid.massstorage.UsbMassStorageDeviceDescriptor
import eu.depau.etchdroid.plugins.telemetry.FeedbackAttachment
import eu.depau.etchdroid.plugins.telemetry.Telemetry
import eu.depau.etchdroid.utils.exception.base.EtchDroidException
import eu.depau.etchdroid.utils.ktexts.activity
import eu.depau.etchdroid.utils.ktexts.getFileName
import eu.depau.etchdroid.utils.ktexts.toHRSize
import eu.depau.etchdroid.utils.ktexts.toast
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.coroutines.resume

private const val LOG_WINDOW_MS = 30 * 60 * 1000L
private const val MAX_LOG_CHARS = 256 * 1024
private const val LOG_PREVIEW_LINES = 12
private const val MAX_SCREENSHOT_WIDTH = 720
private const val SCREENSHOT_JPEG_QUALITY = 85

/** Whether this build can send feedback; it's still disabled while telemetry is off. */
val feedbackSupported: Boolean get() = !Telemetry.isStub

/** One line describing the write, shown to the user in "What's sent". */
fun feedbackJobSummary(context: Context, imageUri: Uri, device: UsbMassStorageDeviceDescriptor) =
    "${imageUri.getFileName(context) ?: imageUri.lastPathSegment} → ${device.name} (${device.vidpid})"

/**
 * Feedback form. Captures a screenshot of the window it's opened from and the app's recent logs,
 * both attached unless the user turns them off. With [error], the error is sent too.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FeedbackSheet(
    onDismissRequest: () -> Unit,
    error: Throwable? = null,
    jobSummary: String? = null,
) {
    val context = LocalContext.current
    val hostView = LocalView.current
    val scope = rememberCoroutineScope()
    val sentMessage = stringResource(R.string.feedback_sent)

    var message by rememberSaveable { mutableStateOf("") }
    var email by rememberSaveable { mutableStateOf("") }
    var attachScreenshot by rememberSaveable { mutableStateOf(true) }
    var attachLogs by rememberSaveable { mutableStateOf(true) }
    var sending by remember { mutableStateOf(false) }
    var whatsSentOpen by remember { mutableStateOf(false) }
    var screenshot by remember { mutableStateOf<Bitmap?>(null) }
    var logs by remember { mutableStateOf<List<String>?>(null) }

    LaunchedEffect(Unit) {
        screenshot = captureWindow(hostView)
        logs = withContext(Dispatchers.IO) { collectAppLogs() }
    }

    ModalBottomSheet(
        onDismissRequest = onDismissRequest,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(start = 24.dp, end = 24.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = stringResource(R.string.send_feedback),
                    style = MaterialTheme.typography.titleLarge,
                )
                Text(
                    text = stringResource(
                        if (error != null) R.string.feedback_intro_error else R.string.feedback_intro
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            if (error != null) {
                AssistChip(
                    onClick = { whatsSentOpen = true },
                    label = { Text(stringResource(R.string.feedback_error_attached)) },
                    leadingIcon = { Icon(Icons.Outlined.BugReport, contentDescription = null) },
                )
            }

            OutlinedTextField(
                value = message,
                onValueChange = { message = it },
                label = { Text(stringResource(R.string.feedback_message_label)) },
                minLines = 3,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = email,
                onValueChange = { email = it },
                label = { Text(stringResource(R.string.feedback_email_label)) },
                supportingText = { Text(stringResource(R.string.feedback_email_supporting)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                modifier = Modifier.fillMaxWidth(),
            )

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = stringResource(R.string.feedback_attach),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                screenshot?.let { bitmap ->
                    AttachmentRow(
                        title = stringResource(R.string.feedback_screenshot),
                        subtitle = stringResource(R.string.feedback_screenshot_description),
                        checked = attachScreenshot,
                        onCheckedChange = { attachScreenshot = it },
                    ) {
                        ScreenshotThumbnail(bitmap, maxWidth = 72.dp, maxHeight = 86.dp)
                    }
                }
                logs?.let { lines ->
                    AttachmentRow(
                        title = stringResource(R.string.feedback_logs),
                        subtitle = stringResource(
                            R.string.feedback_logs_description, lines.charCount().toHRSize()
                        ),
                        checked = attachLogs,
                        onCheckedChange = { attachLogs = it },
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(MaterialTheme.shapes.small)
                                .background(MaterialTheme.colorScheme.secondaryContainer),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                Icons.AutoMirrored.Outlined.Article,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                            )
                        }
                    }
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = { whatsSentOpen = true }) {
                    Text(stringResource(R.string.feedback_whats_sent))
                }
                Spacer(Modifier.weight(1f))
                TextButton(onClick = onDismissRequest) {
                    Text(stringResource(R.string.cancel))
                }
                Button(
                    enabled = message.isNotBlank() && !sending,
                    onClick = {
                        sending = true
                        scope.launch {
                            val attachments = withContext(Dispatchers.Default) {
                                buildList {
                                    if (attachScreenshot) screenshot?.let {
                                        add(FeedbackAttachment("screenshot.jpg", "image/jpeg", it.toJpeg()))
                                    }
                                    if (attachLogs) logs?.let {
                                        add(
                                            FeedbackAttachment(
                                                "logs.txt", "text/plain",
                                                it.joinToString("\n").toByteArray()
                                            )
                                        )
                                    }
                                }
                            }
                            withContext(Dispatchers.IO) {
                                Telemetry.sendFeedback(
                                    message.trim(), email.trim().ifEmpty { null }, error, attachments
                                )
                            }
                            context.toast(sentMessage)
                            onDismissRequest()
                        }
                    },
                ) {
                    Text(stringResource(R.string.send))
                }
            }
        }
    }

    if (whatsSentOpen) {
        WhatsSentDialog(
            onDismissRequest = { whatsSentOpen = false },
            error = error,
            jobSummary = jobSummary,
            screenshot = screenshot.takeIf { attachScreenshot },
            logs = logs.takeIf { attachLogs },
        )
    }
}

@Composable
private fun AttachmentRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    leading: @Composable () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .toggleable(value = checked, onValueChange = onCheckedChange, role = Role.Switch)
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        leading()
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(
                subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(checked = checked, onCheckedChange = null)
    }
}

@Composable
private fun ScreenshotThumbnail(bitmap: Bitmap, maxWidth: Dp, maxHeight: Dp) {
    val shape = RoundedCornerShape(4.dp)
    Image(
        bitmap = bitmap.asImageBitmap(),
        contentDescription = stringResource(R.string.feedback_screenshot),
        contentScale = ContentScale.Fit,
        modifier = Modifier
            .sizeIn(maxWidth = maxWidth, maxHeight = maxHeight)
            .aspectRatio(bitmap.width.toFloat() / bitmap.height)
            .clip(shape)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape),
    )
}

@Composable
private fun WhatsSentDialog(
    onDismissRequest: () -> Unit,
    error: Throwable?,
    jobSummary: String?,
    screenshot: Bitmap?,
    logs: List<String>?,
) {
    val context = LocalContext.current
    val breadcrumbs = remember { Telemetry.recentBreadcrumbs() }
    var showAllLogs by remember { mutableStateOf(false) }

    Dialog(
        onDismissRequest = onDismissRequest,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(modifier = Modifier.fillMaxSize()) {
            Column {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(64.dp)
                        .padding(horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = onDismissRequest) {
                        Icon(Icons.Outlined.Close, contentDescription = stringResource(R.string.close))
                    }
                    Text(
                        stringResource(R.string.feedback_whats_sent_title),
                        style = MaterialTheme.typography.titleLarge,
                    )
                }
                LazyColumn(modifier = Modifier.padding(horizontal = 24.dp)) {
                    item {
                        Text(
                            stringResource(R.string.feedback_whats_sent_intro),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(bottom = 8.dp),
                        )
                    }
                    section(R.string.feedback_device) {
                        Value("${Build.MANUFACTURER} ${Build.MODEL}", "Android ${Build.VERSION.RELEASE}")
                    }
                    section(R.string.feedback_app) {
                        Value(
                            "${stringResource(R.string.app_name)} ${BuildConfig.VERSION_NAME} " +
                                    "(${BuildConfig.VERSION_CODE})"
                        )
                    }
                    if (jobSummary != null) {
                        section(R.string.feedback_this_write) { Value(jobSummary) }
                    }
                    if (error != null) {
                        section(R.string.error) {
                            Value(
                                (error as? EtchDroidException)?.getUiMessage(context)
                                    ?: error.message ?: "",
                                error::class.java.simpleName,
                            )
                        }
                    }
                    if (breadcrumbs.isNotEmpty()) {
                        section(R.string.feedback_recent_steps) {
                            val format = remember { SimpleDateFormat("HH:mm:ss", Locale.getDefault()) }
                            for (breadcrumb in breadcrumbs) {
                                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                    Text(
                                        breadcrumb.timestamp?.let { format.format(it) } ?: "",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    Text(
                                        breadcrumb.message ?: "",
                                        style = MaterialTheme.typography.bodyMedium,
                                    )
                                }
                            }
                        }
                    }
                    if (screenshot != null) {
                        section(R.string.feedback_screenshot) {
                            ScreenshotThumbnail(screenshot, maxWidth = 240.dp, maxHeight = 240.dp)
                        }
                    }
                    if (logs != null) {
                        logsSection(logs, showAllLogs) { showAllLogs = true }
                    }
                }
            }
        }
    }
}

private fun LazyListScope.section(label: Int, content: @Composable ColumnScope.() -> Unit) {
    item {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            SectionLabel(label)
            content()
        }
        HorizontalDivider()
    }
}

private fun LazyListScope.logsSection(logs: List<String>, showAll: Boolean, onShowAll: () -> Unit) {
    item {
        Column(modifier = Modifier.padding(top = 12.dp, bottom = 4.dp)) { SectionLabel(R.string.feedback_logs) }
    }
    val shown = if (showAll) logs else logs.takeLast(LOG_PREVIEW_LINES)
    items(shown) { line ->
        Text(
            line,
            fontFamily = FontFamily.Monospace,
            fontSize = 11.sp,
            lineHeight = 16.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                .padding(horizontal = 12.dp),
        )
    }
    item {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 24.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                pluralStringResource(R.plurals.feedback_log_lines, logs.size, logs.size) +
                        " · " + logs.charCount().toHRSize(),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            if (!showAll && logs.size > LOG_PREVIEW_LINES) {
                TextButton(onClick = onShowAll) { Text(stringResource(R.string.feedback_view_all)) }
            }
        }
    }
}

@Composable
private fun SectionLabel(label: Int) {
    Text(
        stringResource(label),
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.primary,
    )
}

@Composable
private fun Value(text: String, secondary: String? = null) {
    Text(text, style = MaterialTheme.typography.bodyLarge)
    if (secondary != null) {
        Text(
            secondary,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

private fun List<String>.charCount() = sumOf { it.length + 1 }

/** Captures the window [view] is in: the activity's, or a dialog's. */
private suspend fun captureWindow(view: View): Bitmap? {
    val window = (view.parent as? DialogWindowProvider)?.window
        ?: view.context.activity?.window
        ?: return null
    val decor = window.decorView
    if (decor.width == 0 || decor.height == 0)
        return null
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O)
        return decor.drawToBitmap()

    val bitmap = createBitmap(decor.width, decor.height)
    return suspendCancellableCoroutine { continuation ->
        try {
            PixelCopy.request(window, bitmap, { result ->
                continuation.resume(bitmap.takeIf { result == PixelCopy.SUCCESS })
            }, Handler(Looper.getMainLooper()))
        } catch (_: IllegalArgumentException) {
            // The window has no surface yet
            continuation.resume(null)
        }
    }
}

private fun Bitmap.toJpeg(): ByteArray {
    val scaled = if (width > MAX_SCREENSHOT_WIDTH)
        scale(MAX_SCREENSHOT_WIDTH, height * MAX_SCREENSHOT_WIDTH / width)
    else this
    return ByteArrayOutputStream().also {
        scaled.compress(Bitmap.CompressFormat.JPEG, SCREENSHOT_JPEG_QUALITY, it)
    }.toByteArray()
}

/**
 * The app's log lines from the last [LOG_WINDOW_MS], newest kept within [MAX_LOG_CHARS]. Since
 * Android 4.1 logcat only returns the calling app's own lines, so no permission is needed.
 */
private fun collectAppLogs(): List<String>? {
    val since = SimpleDateFormat("MM-dd HH:mm:ss.SSS", Locale.US)
        .format(Date(System.currentTimeMillis() - LOG_WINDOW_MS))
    return try {
        val process = ProcessBuilder("logcat", "-d", "-v", "threadtime", "-t", since).start()
        val lines = ArrayDeque<String>()
        var chars = 0
        process.inputStream.bufferedReader().useLines { sequence ->
            for (line in sequence) {
                lines.addLast(line)
                chars += line.length + 1
                while (chars > MAX_LOG_CHARS)
                    chars -= lines.removeFirst().length + 1
            }
        }
        process.waitFor()
        lines.takeIf { it.isNotEmpty() }
    } catch (_: IOException) {
        null
    }
}
