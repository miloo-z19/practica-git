package com.milo.disciplina

import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

class AlarmActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= 27) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
            )
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )

        val id = intent.getIntExtra(EXTRA_BLOCK, -1)
        val block = if (id == TEST_ID) testBlock() else Repo.get(this).block(id)
        if (block == null) {
            finish()
            return
        }

        setContent {
            DisciplinaTheme {
                AlarmScreen(block) { action ->
                    Actions.respond(this, block.id, action)
                    finish()
                }
            }
        }
    }
}

@Composable
fun AlarmScreen(b: Block, onAction: (String) -> Unit) {
    val pulse = rememberInfiniteTransition(label = "pulse")
    val scale by pulse.animateFloat(
        initialValue = 1f, targetValue = 2.4f,
        animationSpec = infiniteRepeatable(tween(1400, easing = FastOutSlowInEasing), RepeatMode.Restart),
        label = "s",
    )
    val alpha by pulse.animateFloat(
        initialValue = 0.6f, targetValue = 0f,
        animationSpec = infiniteRepeatable(tween(1400, easing = FastOutSlowInEasing), RepeatMode.Restart),
        label = "a",
    )

    Column(
        Modifier.fillMaxSize().background(C.bg).safeDrawingPadding().padding(horizontal = 28.dp, vertical = 24.dp),
    ) {
        Spacer(Modifier.height(48.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(contentAlignment = Alignment.Center, modifier = Modifier.size(20.dp)) {
                Box(
                    Modifier.size(8.dp).graphicsLayer {
                        scaleX = scale; scaleY = scale; this.alpha = alpha
                    }.clip(CircleShape).background(C.accent)
                )
                Box(Modifier.size(8.dp).clip(CircleShape).background(C.accent))
            }
            Spacer(Modifier.width(8.dp))
            Text("ES HORA", style = S.label.copy(fontSize = 12.sp), color = C.accent)
        }
        Spacer(Modifier.height(20.dp))
        Row(verticalAlignment = Alignment.Bottom) {
            Text(Fmt.time(b.hour, b.minute), style = S.stat.copy(fontSize = 96.sp, lineHeight = 96.sp, letterSpacing = (-3).sp), color = C.text)
            Text(" ${Fmt.ampm(b.hour)}", style = S.name.copy(fontSize = 20.sp), color = C.muted, modifier = Modifier.padding(bottom = 16.dp))
        }
        Spacer(Modifier.height(8.dp))
        Text(b.name, style = S.hero.copy(fontSize = 36.sp, lineHeight = 40.sp), color = C.text)
        Spacer(Modifier.height(10.dp))
        Text("${Fmt.dur(b.duration)} · hasta las ${Fmt.fromMin(b.endMin)}", style = S.body.copy(fontSize = 15.sp), color = C.muted)

        Spacer(Modifier.weight(1f))

        PrimaryButton("Empezar ahora", Modifier.fillMaxWidth(), height = 64.dp) { onAction(Actions.DONE) }
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            GhostButton("5 min más", Modifier.weight(1f)) { onAction(Actions.SNOOZE) }
            GhostButton("Saltar", Modifier.weight(1f)) { onAction(Actions.SKIP) }
        }
    }
}
