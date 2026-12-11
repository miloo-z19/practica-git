package com.milo.disciplina

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TimePickerDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.TextStyle as JTextStyle
import java.util.Locale

class MainActivity : ComponentActivity() {
    private var resumeTick by mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        setContent { DisciplinaTheme { App(resumeTick) } }
    }

    override fun onResume() {
        super.onResume()
        AlarmScheduler.scheduleAll(this)
        resumeTick++
    }
}

private val ES = Locale("es", "ES")

// ---------- Permisos ----------

data class Issue(val title: String, val body: String, val intent: Intent)

fun permissionIssues(ctx: Context): List<Issue> {
    val out = mutableListOf<Issue>()
    val pkg = Uri.parse("package:${ctx.packageName}")
    val nm = ctx.getSystemService(NotificationManager::class.java)
    if (!nm.areNotificationsEnabled()) {
        out += Issue(
            "Notificaciones apagadas",
            "Sin esto la alarma no puede sonar.",
            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, ctx.packageName),
        )
    }
    if (Build.VERSION.SDK_INT >= 31) {
        val am = ctx.getSystemService(AlarmManager::class.java)
        if (!am.canScheduleExactAlarms()) {
            out += Issue(
                "Alarmas exactas desactivadas",
                "Actívalas para que suene a la hora justa.",
                Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, pkg),
            )
        }
    }
    if (!Settings.canDrawOverlays(ctx)) {
        out += Issue(
            "Mostrar sobre otras apps",
            "Para que el aviso ocupe toda la pantalla aunque estés usando el teléfono.",
            Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, pkg),
        )
    }
    if (Build.VERSION.SDK_INT >= 34 && !nm.canUseFullScreenIntent()) {
        out += Issue(
            "Pantalla completa desactivada",
            "Permite que la alarma ocupe la pantalla con el teléfono bloqueado.",
            Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, pkg),
        )
    }
    return out
}

// ---------- App ----------

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun App(resumeTick: Int) {
    val ctx = LocalContext.current
    val repo = remember { Repo.get(ctx) }
    val blocks by repo.blocks.collectAsState()
    val logs by repo.logs.collectAsState()

    var tab by rememberSaveable { mutableIntStateOf(0) }
    var editorOpen by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<Block?>(null) }
    var actionFor by remember { mutableStateOf<Block?>(null) }
    var permTick by remember { mutableIntStateOf(0) }

    val notifLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        permTick++
    }
    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
    val issues = remember(resumeTick, permTick) { permissionIssues(ctx) }

    val now by produceState(LocalDateTime.now()) {
        while (true) {
            delay(10_000)
            value = LocalDateTime.now()
        }
    }

    fun openEditor(b: Block?) {
        editing = b
        editorOpen = true
    }

    Column(Modifier.fillMaxSize().background(C.bg).statusBarsPadding()) {
        Box(Modifier.weight(1f)) {
            AnimatedContent(
                targetState = tab,
                transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(120)) },
                label = "tab",
            ) { t ->
                if (t == 0) {
                    TodayScreen(
                        now = now,
                        blocks = blocks,
                        statusOf = { id -> logs[now.toLocalDate().toString()]?.get(id) },
                        streak = remember(blocks, logs, now.toLocalDate()) { repo.streak(now.toLocalDate()) },
                        startDate = repo.startDate,
                        issues = issues,
                        onBlock = { actionFor = it },
                        onMarkDone = { repo.setStatus(LocalDate.now(), it.id, Status.DONE) },
                        onCreate = { openEditor(null) },
                    )
                } else {
                    ScheduleScreen(
                        blocks = blocks,
                        onEdit = { openEditor(it) },
                        onToggle = { b, on -> Actions.save(ctx, b.copy(enabled = on)) },
                        onCreate = { openEditor(null) },
                    )
                }
            }
        }
        BottomBar(tab) { tab = it }
    }

    if (editorOpen) {
        BlockEditor(
            initial = editing,
            onDismiss = { editorOpen = false },
            onSave = { Actions.save(ctx, it) },
            onDelete = { Actions.delete(ctx, it) },
        )
    }

    actionFor?.let { b ->
        BlockActions(
            block = b,
            status = logs[LocalDate.now().toString()]?.get(b.id),
            onDismiss = { actionFor = null },
            onStatus = { s -> repo.setStatus(LocalDate.now(), b.id, s) },
            onEdit = { openEditor(b) },
        )
    }
}

@Composable
fun BottomBar(selected: Int, onSelect: (Int) -> Unit) {
    Column(Modifier.fillMaxWidth().background(C.bg).navigationBarsPadding()) {
        Box(Modifier.fillMaxWidth().height(1.dp).background(C.line))
        Row(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 10.dp)) {
            listOf("Hoy", "Horario").forEachIndexed { i, label ->
                val active = i == selected
                Column(
                    Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).clickable { onSelect(i) }.padding(vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(label, style = S.button, color = if (active) C.text else C.dim)
                    Spacer(Modifier.height(6.dp))
                    Box(
                        Modifier.size(width = if (active) 18.dp else 0.dp, height = 3.dp)
                            .clip(CircleShape).background(C.accent)
                    )
                }
            }
        }
    }
}

// ---------- Hoy ----------

@Composable
fun TodayScreen(
    now: LocalDateTime,
    blocks: List<Block>,
    statusOf: (Int) -> Status?,
    streak: Int,
    startDate: LocalDate,
    issues: List<Issue>,
    onBlock: (Block) -> Unit,
    onMarkDone: (Block) -> Unit,
    onCreate: () -> Unit,
) {
    val ctx = LocalContext.current
    val today = now.toLocalDate()
    val nowMin = now.hour * 60 + now.minute
    val todays = blocks.filter { it.enabled && it.on(today.dayOfWeek) }.sortedBy { it.startMin }
    val current = todays.lastOrNull { nowMin >= it.startMin && nowMin < it.endMin }
    val next = todays.firstOrNull { it.startMin > nowMin }
    val done = todays.count { statusOf(it.id) == Status.DONE }

    val dayName = today.dayOfWeek.getDisplayName(JTextStyle.FULL, ES).uppercase(ES)
    val month = today.month.getDisplayName(JTextStyle.SHORT, ES).uppercase(ES).trimEnd('.')

    LazyColumn(Modifier.fillMaxSize(), contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 32.dp)) {
        item {
            Row(Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, top = 20.dp)) {
                Text("$dayName · ${today.dayOfMonth} $month", style = S.label, color = C.muted)
                Spacer(Modifier.weight(1f))
                Text(Fmt.full(now.hour, now.minute), style = S.label, color = C.muted)
            }
        }

        items(issues) { issue ->
            Row(
                Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp).fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp)).background(C.accentDeep.copy(alpha = 0.45f))
                    .clickable {
                        try {
                            ctx.startActivity(issue.intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                        } catch (e: Exception) {
                        }
                    }
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(issue.title, style = S.name, color = C.text)
                    Text(issue.body, style = S.body, color = C.muted)
                }
                Text("Activar", style = S.button, color = C.accent)
            }
        }

        if (blocks.isEmpty()) {
            item { EmptyState(onCreate) }
            return@LazyColumn
        }

        if (today.isBefore(startDate)) {
            val first = blocks.filter { it.enabled && it.on(startDate.dayOfWeek) }.minByOrNull { it.startMin }
            val startName = startDate.dayOfWeek.getDisplayName(JTextStyle.FULL, ES)
            item {
                Column(Modifier.padding(horizontal = 24.dp).padding(top = 36.dp)) {
                    Text("ARRANCA EL ${startName.uppercase(ES)} ${startDate.dayOfMonth}", style = S.label, color = C.accent)
                    Spacer(Modifier.height(10.dp))
                    Text(if (startDate == today.plusDays(1)) "Mañana empiezas." else "Pronto empiezas.", style = S.hero, color = C.text)
                    Spacer(Modifier.height(10.dp))
                    if (first != null) {
                        Text(
                            "Primer aviso: ${Fmt.full(first.hour, first.minute)} · ${first.name}",
                            style = S.body, color = C.muted,
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    Text("Revisa tu horario en la pestaña Horario.", style = S.body, color = C.dim)
                    Spacer(Modifier.height(28.dp))
                    TestButton()
                }
            }
            return@LazyColumn
        }

        item {
            Column(Modifier.padding(horizontal = 24.dp).padding(top = 36.dp)) {
                when {
                    current != null -> {
                        val st = statusOf(current.id)
                        Text("AHORA", style = S.label, color = C.accent)
                        Spacer(Modifier.height(10.dp))
                        Text(current.name, style = S.hero, color = C.text)
                        Spacer(Modifier.height(10.dp))
                        Text(
                            "Hasta las ${Fmt.fromMin(current.endMin)} · quedan ${Fmt.dur(current.endMin - nowMin)}",
                            style = S.body, color = C.muted,
                        )
                        Spacer(Modifier.height(18.dp))
                        val p by animateFloatAsState(
                            ((nowMin - current.startMin).toFloat() / current.duration).coerceIn(0f, 1f),
                            label = "p",
                        )
                        Box(Modifier.fillMaxWidth().height(4.dp).clip(CircleShape).background(C.surface2)) {
                            Box(Modifier.fillMaxWidth(p).fillMaxHeight().clip(CircleShape).background(C.accent))
                        }
                        if (st == null) {
                            Spacer(Modifier.height(20.dp))
                            PrimaryButton("Ya empecé", height = 48.dp) { onMarkDone(current) }
                        } else {
                            Spacer(Modifier.height(14.dp))
                            Text(
                                if (st == Status.DONE) "Marcado como hecho" else "Lo saltaste",
                                style = S.body, color = if (st == Status.DONE) C.accent else C.dim,
                            )
                        }
                    }
                    next != null -> {
                        Text("SIGUIENTE", style = S.label, color = C.muted)
                        Spacer(Modifier.height(10.dp))
                        Text(next.name, style = S.hero, color = C.text)
                        Spacer(Modifier.height(10.dp))
                        Text(
                            "A las ${Fmt.full(next.hour, next.minute)} · en ${Fmt.dur(next.startMin - nowMin)}",
                            style = S.body, color = C.muted,
                        )
                    }
                    todays.isNotEmpty() -> {
                        Text("DÍA CERRADO", style = S.label, color = C.muted)
                        Spacer(Modifier.height(10.dp))
                        Text(if (done == todays.size) "Cumpliste todo." else "Listo por hoy.", style = S.hero, color = C.text)
                    }
                    else -> {
                        Text("SIN BLOQUES HOY", style = S.label, color = C.muted)
                        Spacer(Modifier.height(10.dp))
                        Text("Día libre.", style = S.hero, color = C.text)
                    }
                }
            }
        }

        if (todays.isNotEmpty()) {
            item {
                Row(Modifier.padding(horizontal = 24.dp).padding(top = 36.dp)) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            buildAnnotatedString {
                                append("$done")
                                withStyle(SpanStyle(color = C.dim)) { append("/${todays.size}") }
                            },
                            style = S.stat, color = C.text,
                        )
                        Text("HECHOS HOY", style = S.label, color = C.muted)
                    }
                    Column(Modifier.weight(1f)) {
                        Text("$streak", style = S.stat, color = if (streak > 0) C.accent else C.text)
                        Text(if (streak == 1) "DÍA SEGUIDO" else "DÍAS SEGUIDOS", style = S.label, color = C.muted)
                    }
                }
                Spacer(Modifier.height(18.dp))
                Row(Modifier.padding(horizontal = 24.dp).fillMaxWidth().height(6.dp), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                    todays.forEach { b ->
                        val st = statusOf(b.id)
                        val color = when {
                            st == Status.DONE -> C.accent
                            st == Status.SKIP -> C.dim
                            b == current -> C.text
                            nowMin >= b.endMin -> C.accentDeep
                            else -> C.surface2
                        }
                        Box(Modifier.weight(b.duration.toFloat()).fillMaxHeight().clip(CircleShape).background(color))
                    }
                }
            }

            item {
                Text("TU DÍA", style = S.label, color = C.muted, modifier = Modifier.padding(start = 24.dp, top = 40.dp, bottom = 12.dp))
            }

            items(todays, key = { it.id }) { b ->
                TimelineRow(
                    b = b,
                    status = statusOf(b.id),
                    isCurrent = b == current,
                    isPast = nowMin >= b.endMin,
                    isFirst = b == todays.first(),
                    isLast = b == todays.last(),
                    onClick = { onBlock(b) },
                )
            }
        }
    }
}

@Composable
fun EmptyState(onCreate: () -> Unit) {
    Column(Modifier.padding(horizontal = 24.dp).padding(top = 64.dp)) {
        Text("EMPIEZA AQUÍ", style = S.label, color = C.accent)
        Spacer(Modifier.height(12.dp))
        Text("Arma tu día\nen bloques.", style = S.hero.copy(fontSize = 44.sp, lineHeight = 46.sp), color = C.text)
        Spacer(Modifier.height(16.dp))
        Text(
            "Cada bloque tiene hora, duración y días. Cuando toca empezar, suena la alarma y marcas si lo hiciste o no.",
            style = S.body.copy(fontSize = 15.sp, lineHeight = 22.sp), color = C.muted,
        )
        Spacer(Modifier.height(28.dp))
        PrimaryButton("Crear primer bloque") { onCreate() }
    }
}

@Composable
fun TimelineRow(
    b: Block,
    status: Status?,
    isCurrent: Boolean,
    isPast: Boolean,
    isFirst: Boolean,
    isLast: Boolean,
    onClick: () -> Unit,
) {
    val nameColor = when {
        status == Status.SKIP -> C.dim
        status == Status.DONE -> C.muted
        isCurrent -> C.text
        isPast -> C.muted
        else -> C.text
    }
    Row(
        Modifier.fillMaxWidth().height(IntrinsicSize.Min).clickable(onClick = onClick)
            .background(if (isCurrent) C.surface else Color.Transparent)
            .padding(horizontal = 24.dp),
    ) {
        Column(Modifier.width(62.dp).padding(top = 16.dp)) {
            Text(Fmt.time(b.hour, b.minute), style = S.num.copy(fontSize = 15.sp), color = if (isCurrent) C.text else C.muted)
            Text(Fmt.ampm(b.hour), style = S.num.copy(fontSize = 11.sp), color = C.dim)
        }
        Box(
            Modifier.width(28.dp).fillMaxHeight().drawBehind {
                val x = size.width / 2
                val dotY = 16.dp.toPx() + 9.dp.toPx()
                if (!isFirst) drawLine(C.line, Offset(x, 0f), Offset(x, dotY), strokeWidth = 1.5.dp.toPx())
                if (!isLast) drawLine(C.line, Offset(x, dotY), Offset(x, size.height), strokeWidth = 1.5.dp.toPx())
            },
            contentAlignment = Alignment.TopCenter,
        ) {
            Box(Modifier.padding(top = 18.dp)) { Dot(status, isCurrent, isPast) }
        }
        Column(Modifier.weight(1f).padding(top = 14.dp, bottom = 18.dp, start = 8.dp)) {
            Text(b.name, style = S.name, color = nameColor, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(2.dp))
            Text(Fmt.dur(b.duration), style = S.body.copy(fontSize = 13.sp), color = C.dim)
        }
        val tag = when {
            status == Status.DONE -> "Hecho" to C.accent
            status == Status.SKIP -> "Saltado" to C.dim
            isCurrent -> "Ahora" to C.text
            isPast -> "Sin marcar" to C.dim
            else -> null
        }
        if (tag != null) {
            Text(tag.first, style = S.num.copy(fontSize = 12.sp), color = tag.second, modifier = Modifier.padding(top = 17.dp))
        }
    }
}

@Composable
fun Dot(status: Status?, isCurrent: Boolean, isPast: Boolean) {
    when {
        status == Status.DONE -> Box(Modifier.size(14.dp).clip(CircleShape).background(C.accent))
        status == Status.SKIP -> Box(Modifier.size(14.dp).clip(CircleShape).border(1.5.dp, C.dim, CircleShape))
        isCurrent -> Box(
            Modifier.size(14.dp).clip(CircleShape).background(C.accent.copy(alpha = 0.25f)),
            contentAlignment = Alignment.Center,
        ) { Box(Modifier.size(8.dp).clip(CircleShape).background(C.accent)) }
        isPast -> Box(Modifier.size(14.dp).clip(CircleShape).border(1.5.dp, C.accentDeep, CircleShape).background(C.bg))
        else -> Box(Modifier.size(14.dp).clip(CircleShape).background(C.bg).border(1.5.dp, C.muted, CircleShape))
    }
}

// ---------- Horario ----------

@Composable
fun ScheduleScreen(
    blocks: List<Block>,
    onEdit: (Block) -> Unit,
    onToggle: (Block, Boolean) -> Unit,
    onCreate: () -> Unit,
) {
    Box(Modifier.fillMaxSize()) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 110.dp)) {
            item {
                Column(Modifier.padding(start = 24.dp, end = 24.dp, top = 28.dp, bottom = 20.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Horario", style = S.title, color = C.text)
                        Spacer(Modifier.weight(1f))
                        TestButton(compact = true)
                    }
                    Spacer(Modifier.height(4.dp))
                    val weekly = blocks.filter { it.enabled }.sumOf { b -> b.duration * Integer.bitCount(b.days) }
                    Text(
                        if (blocks.isEmpty()) "Todavía no tienes bloques."
                        else "${blocks.size} ${if (blocks.size == 1) "bloque" else "bloques"} · ${Fmt.dur(weekly)} por semana",
                        style = S.body, color = C.muted,
                    )
                }
            }
            items(blocks, key = { it.id }) { b ->
                Box(Modifier.padding(horizontal = 24.dp)) {
                    Box(Modifier.fillMaxWidth().height(1.dp).background(C.line))
                }
                Row(
                    Modifier.fillMaxWidth().clickable { onEdit(b) }.padding(horizontal = 24.dp, vertical = 18.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.width(78.dp)) {
                        Text(Fmt.time(b.hour, b.minute), style = S.stat.copy(fontSize = 24.sp, lineHeight = 26.sp), color = if (b.enabled) C.text else C.dim)
                        Text(Fmt.ampm(b.hour), style = S.num.copy(fontSize = 11.sp), color = C.dim)
                    }
                    Column(Modifier.weight(1f)) {
                        Text(b.name, style = S.name, color = if (b.enabled) C.text else C.dim, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Spacer(Modifier.height(4.dp))
                        Text(
                            buildAnnotatedString {
                                withStyle(SpanStyle(color = C.muted)) { append(Fmt.dur(b.duration)) }
                                append("   ")
                                Fmt.dayLetters.forEachIndexed { i, l ->
                                    val on = (b.days and (1 shl i)) != 0
                                    withStyle(SpanStyle(color = if (on) C.accent else C.dim)) { append(l) }
                                    if (i < 6) append(" ")
                                }
                            },
                            style = S.num.copy(fontSize = 12.sp, letterSpacing = 0.5.sp),
                        )
                    }
                    Switch(
                        checked = b.enabled,
                        onCheckedChange = { onToggle(b, it) },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = C.bg,
                            checkedTrackColor = C.accent,
                            checkedBorderColor = C.accent,
                            uncheckedThumbColor = C.muted,
                            uncheckedTrackColor = C.surface2,
                            uncheckedBorderColor = C.line,
                        ),
                    )
                }
            }
        }
        Box(
            Modifier.align(Alignment.BottomEnd).padding(20.dp)
                .clip(RoundedCornerShape(50)).background(C.accent)
                .clickable { onCreate() }
                .padding(horizontal = 22.dp, vertical = 16.dp),
        ) {
            Text("+  Nuevo bloque", style = S.button, color = C.bg)
        }
    }
}

// ---------- Acciones de un bloque ----------

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BlockActions(
    block: Block,
    status: Status?,
    onDismiss: () -> Unit,
    onStatus: (Status?) -> Unit,
    onEdit: () -> Unit,
) {
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    fun close(after: () -> Unit) {
        scope.launch { sheet.hide() }.invokeOnCompletion {
            after()
            onDismiss()
        }
    }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheet,
        containerColor = C.surface,
        dragHandle = { SheetHandle() },
    ) {
        Column(Modifier.padding(horizontal = 24.dp).padding(bottom = 24.dp).navigationBarsPadding()) {
            Text(
                "${Fmt.full(block.hour, block.minute)} – ${Fmt.fromMin(block.endMin)}".uppercase(),
                style = S.label, color = C.muted,
            )
            Spacer(Modifier.height(8.dp))
            Text(block.name, style = S.title, color = C.text)
            Spacer(Modifier.height(24.dp))
            if (status != Status.DONE) SheetRow("Marcar como hecho", C.accent) { close { onStatus(Status.DONE) } }
            if (status != Status.SKIP) SheetRow("Saltar por hoy", C.text) { close { onStatus(Status.SKIP) } }
            if (status != null) SheetRow("Quitar marca", C.text) { close { onStatus(null) } }
            SheetRow("Editar bloque", C.muted) { close { onEdit() } }
        }
    }
}

@Composable
fun SheetHandle() {
    Box(Modifier.padding(top = 12.dp, bottom = 16.dp).size(width = 36.dp, height = 4.dp).clip(CircleShape).background(C.line))
}

@Composable
fun SheetRow(text: String, color: Color, onClick: () -> Unit) {
    Column {
        Box(Modifier.fillMaxWidth().height(1.dp).background(C.line))
        Text(
            text, style = S.button.copy(fontSize = 16.sp), color = color,
            modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 18.dp),
        )
    }
}

// ---------- Editor ----------

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BlockEditor(
    initial: Block?,
    onDismiss: () -> Unit,
    onSave: (Block) -> Unit,
    onDelete: (Block) -> Unit,
) {
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    val defaultHour = remember { (LocalTime.now().hour + 1) % 24 }

    var name by remember { mutableStateOf(initial?.name ?: "") }
    var hour by remember { mutableIntStateOf(initial?.hour ?: defaultHour) }
    var minute by remember { mutableIntStateOf(initial?.minute ?: 0) }
    var duration by remember { mutableIntStateOf(initial?.duration ?: 60) }
    var days by remember { mutableIntStateOf(initial?.days ?: 0b0011111) }
    var picking by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }

    fun close(after: () -> Unit) {
        scope.launch { sheet.hide() }.invokeOnCompletion {
            after()
            onDismiss()
        }
    }

    val valid = name.isNotBlank() && days != 0

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheet,
        containerColor = C.surface,
        dragHandle = { SheetHandle() },
    ) {
        Column(Modifier.padding(horizontal = 24.dp).padding(bottom = 20.dp).navigationBarsPadding().imePadding()) {
            Text(if (initial == null) "NUEVO BLOQUE" else "EDITAR BLOQUE", style = S.label, color = C.muted)
            Spacer(Modifier.height(14.dp))
            BasicTextField(
                value = name,
                onValueChange = { name = it.take(40) },
                singleLine = true,
                textStyle = S.title.copy(fontSize = 28.sp, color = C.text),
                cursorBrush = SolidColor(C.accent),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                decorationBox = { inner ->
                    Box {
                        if (name.isEmpty()) Text("¿Qué vas a hacer?", style = S.title.copy(fontSize = 28.sp), color = C.dim)
                        inner()
                    }
                },
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(10.dp))
            Box(Modifier.fillMaxWidth().height(1.dp).background(C.line))

            Spacer(Modifier.height(26.dp))
            Text("EMPIEZA", style = S.label, color = C.muted)
            Spacer(Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.Bottom, modifier = Modifier.clickable { picking = true }) {
                Text(Fmt.time(hour, minute), style = S.stat.copy(fontSize = 44.sp, lineHeight = 46.sp), color = C.text)
                Text(" ${Fmt.ampm(hour)}", style = S.name, color = C.muted, modifier = Modifier.padding(bottom = 6.dp))
                Spacer(Modifier.width(14.dp))
                Text(
                    "termina ${Fmt.fromMin(hour * 60 + minute + duration)}",
                    style = S.body, color = C.dim, modifier = Modifier.padding(bottom = 7.dp),
                )
            }

            Spacer(Modifier.height(24.dp))
            Text("DURACIÓN", style = S.label, color = C.muted)
            Spacer(Modifier.height(10.dp))
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(15, 30, 45, 60, 90, 120, 180).forEach { d ->
                    Pill(Fmt.dur(d), selected = duration == d) { duration = d }
                }
            }

            Spacer(Modifier.height(24.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("DÍAS", style = S.label, color = C.muted)
                Spacer(Modifier.weight(1f))
                QuickDays("Lun–Vie") { days = 0b0011111 }
                QuickDays("Todos") { days = 0b1111111 }
                QuickDays("Finde") { days = 0b1100000 }
            }
            Spacer(Modifier.height(10.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Fmt.dayLetters.forEachIndexed { i, l ->
                    val on = (days and (1 shl i)) != 0
                    Box(
                        Modifier.weight(1f).aspectRatio(1f).clip(CircleShape)
                            .background(if (on) C.accent else C.surface2)
                            .clickable { days = days xor (1 shl i) },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(l, style = S.button, color = if (on) C.bg else C.muted)
                    }
                }
            }

            Spacer(Modifier.height(30.dp))
            PrimaryButton("Guardar", Modifier.fillMaxWidth(), enabled = valid) {
                val b = Block(
                    id = initial?.id ?: 0,
                    name = name.trim(),
                    hour = hour,
                    minute = minute,
                    duration = duration,
                    days = days,
                    enabled = initial?.enabled ?: true,
                )
                close { onSave(b) }
            }
            if (initial != null) {
                Spacer(Modifier.height(6.dp))
                Text(
                    if (confirmDelete) "Toca otra vez para eliminar" else "Eliminar bloque",
                    style = S.button, color = if (confirmDelete) C.accent else C.dim,
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable {
                        if (confirmDelete) close { onDelete(initial) } else confirmDelete = true
                    }.padding(vertical = 14.dp),
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                )
            }
        }
    }

    if (picking) {
        val tp = rememberTimePickerState(initialHour = hour, initialMinute = minute, is24Hour = false)
        AlertDialog(
            onDismissRequest = { picking = false },
            containerColor = C.surface,
            confirmButton = {
                TextButton(onClick = {
                    hour = tp.hour
                    minute = tp.minute
                    picking = false
                }) { Text("Listo", style = S.button, color = C.accent) }
            },
            dismissButton = {
                TextButton(onClick = { picking = false }) { Text("Cancelar", style = S.button, color = C.muted) }
            },
            text = {
                TimePicker(
                    state = tp,
                    colors = TimePickerDefaults.colors(
                        clockDialColor = C.surface2,
                        clockDialSelectedContentColor = C.bg,
                        clockDialUnselectedContentColor = C.text,
                        selectorColor = C.accent,
                        containerColor = C.surface,
                        periodSelectorBorderColor = C.line,
                        periodSelectorSelectedContainerColor = C.accent,
                        periodSelectorUnselectedContainerColor = Color.Transparent,
                        periodSelectorSelectedContentColor = C.bg,
                        periodSelectorUnselectedContentColor = C.muted,
                        timeSelectorSelectedContainerColor = C.accent,
                        timeSelectorUnselectedContainerColor = C.surface2,
                        timeSelectorSelectedContentColor = C.bg,
                        timeSelectorUnselectedContentColor = C.text,
                    ),
                )
            },
        )
    }
}

@Composable
fun Pill(text: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.clip(RoundedCornerShape(50))
            .background(if (selected) C.text else C.surface2)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 10.dp),
    ) {
        Text(text, style = S.num.copy(fontSize = 14.sp), color = if (selected) C.bg else C.text)
    }
}

@Composable
fun QuickDays(text: String, onClick: () -> Unit) {
    Text(
        text, style = S.num.copy(fontSize = 12.sp), color = C.muted,
        modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable(onClick = onClick).padding(horizontal = 8.dp, vertical = 4.dp),
    )
}

@Composable
fun TestButton(compact: Boolean = false) {
    val ctx = LocalContext.current
    var sent by remember { mutableStateOf(false) }
    LaunchedEffect(sent) {
        if (sent) {
            delay(20_000)
            sent = false
        }
    }
    val label = if (sent) "Llega en 15 s…" else "Probar aviso"
    val click = {
        if (!sent) {
            AlarmScheduler.test(ctx)
            sent = true
        }
    }
    if (compact) {
        Text(
            label, style = S.num.copy(fontSize = 13.sp), color = if (sent) C.accent else C.muted,
            modifier = Modifier.clip(RoundedCornerShape(50)).background(C.surface2).clickable { click() }
                .padding(horizontal = 14.dp, vertical = 8.dp),
        )
    } else {
        GhostButton(label) { click() }
    }
}
