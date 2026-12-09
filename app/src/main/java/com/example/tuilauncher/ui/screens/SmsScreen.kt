package com.example.tuilauncher.ui.screens

import android.Manifest
import android.app.role.RoleManager
import android.content.Intent
import android.os.Build
import android.provider.Telephony
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withLink
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.example.tuilauncher.data.SmsLiveEvents
import com.example.tuilauncher.data.SmsRepository
import com.example.tuilauncher.data.SmsThread
import com.example.tuilauncher.data.TuiThemeState
import com.example.tuilauncher.ui.theme.TuiColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val DIGITS_REGEX = Regex("[0-9]{3,}")

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun SmsScreen(
    smsRepo: SmsRepository,
    leftHandedMode: Boolean,
    invertCategorySwipe: Boolean,
    multiCategorySwipe: Boolean,
    categorySwipeStepDp: Float,
    initialThreadId: Long? = null,
    openRequestTick: Int = 0
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var refreshTick by remember { mutableIntStateOf(0) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) refreshTick += 1
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    var hasPermission by remember(refreshTick) { mutableStateOf(smsRepo.hasSmsPermission()) }
    var hasNotifPermission by remember(refreshTick) { mutableStateOf(smsRepo.hasNotificationPermission()) }
    var isDefaultSms by remember(refreshTick) { mutableStateOf(smsRepo.isDefaultSmsApp()) }

    val permLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        refreshTick += 1
    }
    val roleLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        refreshTick += 1
    }

    var threads by remember { mutableStateOf<List<SmsThread>>(emptyList()) }
    LaunchedEffect(hasPermission, refreshTick, SmsLiveEvents.tick) {
        threads = if (hasPermission) {
            withContext(Dispatchers.IO) { smsRepo.loadThreads() }
        } else {
            emptyList()
        }
    }

    var selectedIdx by remember { mutableIntStateOf(0) }
    if (selectedIdx > threads.lastIndex && threads.isNotEmpty()) {
        selectedIdx = 0
    }

    val scope = rememberCoroutineScope()

    LaunchedEffect(openRequestTick, threads) {
        if (openRequestTick > 0 && initialThreadId != null && threads.isNotEmpty()) {
            val found = threads.indexOfFirst { it.threadId == initialThreadId }
            if (found >= 0) {
                selectedIdx = found
                val tr = threads[found]
                if (tr.unreadCount > 0) {
                    withContext(Dispatchers.IO) { smsRepo.markThreadAsRead(tr.threadId) }
                    refreshTick += 1
                }
            }
        }
    }

    var actionMenuThread by remember { mutableStateOf<SmsThread?>(null) }
    var deletingThread by remember { mutableStateOf<SmsThread?>(null) }
    var copiedMessageId by remember { mutableStateOf<Long?>(null) }
    var replyText by remember { mutableStateOf("") }

    LaunchedEffect(copiedMessageId) {
        if (copiedMessageId != null) {
            delay(1800L)
            copiedMessageId = null
        }
    }

    val clipboard = LocalClipboardManager.current
    val threadsListState = rememberLazyListState()
    val messagesListState = rememberLazyListState()
    val dateFmt = remember { SimpleDateFormat("dd.MM HH:mm", Locale.getDefault()) }

    val activeThread = threads.getOrNull(selectedIdx)
    LaunchedEffect(activeThread?.threadId, activeThread?.messages?.size) {
        val msgs = activeThread?.messages ?: return@LaunchedEffect
        if (msgs.isNotEmpty()) {
            messagesListState.scrollToItem(msgs.lastIndex)
        }
    }

    fun markReadIfNeeded(thread: SmsThread) {
        if (thread.unreadCount > 0) {
            scope.launch {
                withContext(Dispatchers.IO) { smsRepo.markThreadAsRead(thread.threadId) }
                refreshTick += 1
            }
        }
    }

    Column(
        modifier = Modifier
        .fillMaxSize()
        .padding(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "┌─[ СМС : ${activeThread?.address ?: threads.size} ]",
                 color = TuiColors.TextAccent,
                 maxLines = 1,
                 overflow = TextOverflow.Ellipsis,
                 modifier = Modifier.weight(1f)
            )
            Text(
                text = "[ ↻ ]",
                 color = TuiColors.TextAccent,
                 modifier = Modifier
                 .clickable { refreshTick += 1 }
                 .padding(horizontal = 4.dp)
            )
        }

        if (!isDefaultSms) {
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "[ Сделать СМС по умолчанию (для удаления/отправки) ]",
                 color = TuiColors.Accent,
                 fontSize = 12.sp,
                 modifier = Modifier
                 .fillMaxWidth()
                 .border(1.dp, TuiColors.Accent)
                 .clickable {
                     if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                         val rm = context.getSystemService(RoleManager::class.java)
                         if (rm != null && rm.isRoleAvailable(RoleManager.ROLE_SMS)) {
                             roleLauncher.launch(rm.createRequestRoleIntent(RoleManager.ROLE_SMS))
                         }
                     } else {
                         val intent = Intent(Telephony.Sms.Intents.ACTION_CHANGE_DEFAULT).apply {
                             putExtra(Telephony.Sms.Intents.EXTRA_PACKAGE_NAME, context.packageName)
                         }
                         roleLauncher.launch(intent)
                     }
                 }
                 .padding(8.dp)
            )
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !hasNotifPermission) {
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "[ Включить уведомления СМС ]",
                 color = TuiColors.Accent,
                 fontSize = 12.sp,
                 modifier = Modifier
                 .fillMaxWidth()
                 .border(1.dp, TuiColors.Border)
                 .clickable {
                     permLauncher.launch(arrayOf(Manifest.permission.POST_NOTIFICATIONS))
                 }
                 .padding(8.dp)
            )
        }

        Spacer(modifier = Modifier.height(6.dp))

        if (!hasPermission) {
            Column(
                modifier = Modifier
                .fillMaxSize()
                .border(1.dp, TuiColors.Border)
                .padding(16.dp),
                   verticalArrangement = Arrangement.Center,
                   horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = "Нужен доступ к СМС",
                     color = TuiColors.TextPrimary
                )
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = "[ Выдать доступ к СМС ]",
                     color = TuiColors.Accent,
                     modifier = Modifier
                     .border(1.dp, TuiColors.Accent)
                     .clickable {
                         val perms = buildList {
                             add(Manifest.permission.READ_SMS)
                             add(Manifest.permission.RECEIVE_SMS)
                             add(Manifest.permission.SEND_SMS)
                             if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                 add(Manifest.permission.POST_NOTIFICATIONS)
                             }
                         }.toTypedArray()
                         permLauncher.launch(perms)
                     }
                     .padding(10.dp)
                )
            }
            return@Column
        }

        Row(
            modifier = Modifier
            .fillMaxSize()
            .border(1.dp, TuiColors.Border)
        ) {
            val curThreads by rememberUpdatedState(threads)
            val curIdx by rememberUpdatedState(selectedIdx)
            val curInvert by rememberUpdatedState(invertCategorySwipe)
            val curMulti by rememberUpdatedState(multiCategorySwipe)
            val curStepDp by rememberUpdatedState(categorySwipeStepDp)

            val threadsPane: @Composable RowScope.() -> Unit = {
                LazyColumn(
                    state = threadsListState,
                    userScrollEnabled = false,
                    modifier = Modifier
                    .weight(0.35f)
                    .fillMaxHeight()
                    .pointerInput(Unit) {
                        var dragSum = 0f
                        var stepped = false
                        detectVerticalDragGestures(
                            onDragStart = {
                                dragSum = 0f
                                stepped = false
                            },
                            onVerticalDrag = { _, dragAmount ->
                                if (!curMulti && stepped) return@detectVerticalDragGestures
                                    val thresholdPx = curStepDp.dp.toPx()
                                    dragSum += dragAmount
                                    val list = curThreads
                                    if (list.isNotEmpty()) {
                                        val goDown = if (curInvert) dragSum < -thresholdPx else dragSum > thresholdPx
                                        val goUp = if (curInvert) dragSum > thresholdPx else dragSum < -thresholdPx
                                        if (goDown) {
                                            val nextIdx = if (curIdx < list.lastIndex) curIdx + 1 else 0
                                            selectedIdx = nextIdx
                                            markReadIfNeeded(list[nextIdx])
                                            dragSum = 0f
                                            stepped = true
                                            scope.launch { threadsListState.animateScrollToItem(nextIdx) }
                                        } else if (goUp) {
                                            val prevIdx = if (curIdx > 0) curIdx - 1 else list.lastIndex
                                            selectedIdx = prevIdx
                                            markReadIfNeeded(list[prevIdx])
                                            dragSum = 0f
                                            stepped = true
                                            scope.launch { threadsListState.animateScrollToItem(prevIdx) }
                                        }
                                    }
                            }
                        )
                    }
                    .padding(vertical = 6.dp)
                ) {
                    itemsIndexed(threads, key = { _, item -> item.threadId }) { idx, thread ->
                        val isSel = idx == selectedIdx
                        Row(
                            modifier = Modifier
                            .fillMaxWidth()
                            .background(if (isSel) TuiColors.Surface else Color.Transparent)
                            .combinedClickable(
                                onClick = {
                                    selectedIdx = idx
                                    markReadIfNeeded(thread)
                                },
                                onLongClick = { actionMenuThread = thread }
                            )
                            .padding(horizontal = 8.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (isSel) "> " else "  ",
                                 color = TuiColors.TextAccent
                            )
                            Text(
                                text = thread.address,
                                 color = if (isSel) TuiColors.TextAccent else TuiColors.TextMuted,
                                 fontSize = 12.sp,
                                 maxLines = 1,
                                 overflow = TextOverflow.Ellipsis,
                                 modifier = Modifier.weight(1f)
                            )
                            if (thread.unreadCount > 0) {
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = "${thread.unreadCount}",
                                     color = if (thread.isMuted) TuiColors.TextMuted else TuiColors.TextAccent,
                                     fontSize = 12.sp
                                )
                            } else if (thread.isMuted) {
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = "×",
                                     color = TuiColors.TextMuted,
                                     fontSize = 11.sp
                                )
                            }
                        }
                    }
                }
            }

            val messagesPane: @Composable RowScope.() -> Unit = {
                val msgs = activeThread?.messages ?: emptyList()
                val linkStyle = TextLinkStyles(
                    style = SpanStyle(
                        color = TuiColors.Accent,
                        textDecoration = TextDecoration.Underline
                    )
                )
                Column(
                    modifier = Modifier
                    .weight(0.65f)
                    .fillMaxHeight()
                ) {
                    LazyColumn(
                        state = messagesListState,
                        modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(8.dp),
                               verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        itemsIndexed(msgs, key = { _, m -> m.id }) { _, msg ->
                            val dir = if (msg.isIncoming) "←" else "→"
                            val timeStr = remember(msg.dateMillis) { dateFmt.format(Date(msg.dateMillis)) }

                            val annotatedBody = remember(msg.id, msg.body, TuiColors.Accent) {
                                buildAnnotatedString {
                                    var lastEnd = 0
                                    DIGITS_REGEX.findAll(msg.body).forEach { match ->
                                        if (match.range.first > lastEnd) {
                                            append(msg.body.substring(lastEnd, match.range.first))
                                        }
                                        val digits = match.value
                                        withLink(
                                            LinkAnnotation.Clickable(
                                                tag = "digits_$digits",
                                                styles = linkStyle
                                            ) {
                                                clipboard.setText(AnnotatedString(digits))
                                                copiedMessageId = msg.id
                                            }
                                        ) {
                                            append(digits)
                                        }
                                        lastEnd = match.range.last + 1
                                    }
                                    if (lastEnd < msg.body.length) {
                                        append(msg.body.substring(lastEnd))
                                    }
                                }
                            }

                            Column(
                                modifier = Modifier
                                .fillMaxWidth()
                                .background(TuiColors.Surface)
                                .border(
                                    1.dp,
                                    if (msg.isIncoming) TuiColors.Border else TuiColors.Accent
                                )
                                .padding(8.dp)
                            ) {
                                Text(
                                    text = "[$dir $timeStr]",
                                     color = if (msg.isIncoming) TuiColors.TextMuted else TuiColors.TextAccent,
                                     fontSize = 11.sp
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = annotatedBody,
                                     style = TextStyle(
                                         fontFamily = TuiThemeState.fontFamily,
                                         color = TuiColors.TextPrimary,
                                         fontSize = 13.sp
                                     )
                                )
                                if (copiedMessageId == msg.id) {
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = "скопировано",
                                         color = TuiColors.TextAccent,
                                         fontSize = 11.sp
                                    )
                                }
                            }
                        }
                    }

                    if (activeThread != null) {
                        Row(
                            modifier = Modifier
                            .fillMaxWidth()
                            .padding(6.dp)
                            .background(TuiColors.Surface)
                            .border(1.dp, TuiColors.Border)
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(text = "> ", color = TuiColors.TextAccent)
                            Box(modifier = Modifier.weight(1f)) {
                                if (replyText.isEmpty()) {
                                    Text(
                                        text = "ответить...",
                                         color = TuiColors.TextMuted,
                                         fontSize = 13.sp
                                    )
                                }
                                BasicTextField(
                                    value = replyText,
                                    onValueChange = { replyText = it },
                                    singleLine = true,
                                    textStyle = TextStyle(
                                        fontFamily = TuiThemeState.fontFamily,
                                        fontSize = 13.sp,
                                        color = TuiColors.TextPrimary
                                    ),
                                    cursorBrush = SolidColor(TuiColors.Accent),
                                               modifier = Modifier.fillMaxWidth()
                                )
                            }
                            Text(
                                text = " [ → ]",
                                 color = TuiColors.Accent,
                                 modifier = Modifier.clickable {
                                     if (smsRepo.sendSms(activeThread.address, replyText)) {
                                         replyText = ""
                                         markReadIfNeeded(activeThread)
                                         refreshTick += 1
                                     }
                                 }
                            )
                        }
                    }
                }
            }

            if (leftHandedMode) {
                threadsPane()
                Box(modifier = Modifier.width(1.dp).fillMaxHeight().background(TuiColors.Border))
                messagesPane()
            } else {
                messagesPane()
                Box(modifier = Modifier.width(1.dp).fillMaxHeight().background(TuiColors.Border))
                threadsPane()
            }
        }
    }

    actionMenuThread?.let { tr ->
        Dialog(onDismissRequest = { actionMenuThread = null }) {
            Column(
                modifier = Modifier
                .fillMaxWidth()
                .background(TuiColors.Background)
                .border(1.dp, TuiColors.Accent)
                .padding(14.dp)
            ) {
                Text(
                    text = "[ ${tr.address} ]",
                     color = TuiColors.Accent,
                     maxLines = 1,
                     overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(12.dp))

                Row(
                    modifier = Modifier
                    .fillMaxWidth()
                    .background(TuiColors.Surface)
                    .border(1.dp, TuiColors.Border)
                    .clickable {
                        smsRepo.toggleThreadMuted(tr.threadId)
                        actionMenuThread = null
                        refreshTick += 1
                    }
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (tr.isMuted) "[ 🔔 ВКЛ. УВЕДОМЛЕНИЯ ]" else "[ 🔇 ЗАГЛУШИТЬ ]",
                         color = TuiColors.TextPrimary
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))

                Row(
                    modifier = Modifier
                    .fillMaxWidth()
                    .background(TuiColors.Surface)
                    .border(1.dp, TuiColors.Border)
                    .clickable {
                        actionMenuThread = null
                        deletingThread = tr
                    }
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(text = "[ × УДАЛИТЬ ]", color = TuiColors.Accent)
                }

                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    Text(
                        text = "[ ОТМЕНА ]",
                         color = TuiColors.TextMuted,
                         modifier = Modifier
                         .clickable { actionMenuThread = null }
                         .padding(8.dp)
                    )
                }
            }
        }
    }

    deletingThread?.let { tr ->
        Dialog(onDismissRequest = { deletingThread = null }) {
            Column(
                modifier = Modifier
                .fillMaxWidth()
                .background(TuiColors.Background)
                .border(1.dp, TuiColors.Accent)
                .padding(14.dp)
            ) {
                Text(text = "[ УДАЛЕНИЕ ЧАТА ]", color = TuiColors.Accent)
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = "Удалить чат «${tr.address}» и всю его историю из телефона?",
                     color = TuiColors.TextPrimary
                )
                Spacer(modifier = Modifier.height(14.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    Text(
                        text = "[ ОТМЕНА ]",
                         color = TuiColors.TextMuted,
                         modifier = Modifier
                         .clickable { deletingThread = null }
                         .padding(8.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "[ УДАЛИТЬ ]",
                         color = TuiColors.Accent,
                         modifier = Modifier
                         .clickable {
                             smsRepo.deleteThread(tr.threadId)
                             deletingThread = null
                             refreshTick += 1
                         }
                         .padding(8.dp)
                    )
                }
            }
        }
    }
}
