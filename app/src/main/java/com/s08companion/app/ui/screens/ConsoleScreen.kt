package com.s08companion.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.s08companion.app.ui.ConsoleViewModel
import com.s08companion.app.ui.components.TopBar
import com.s08companion.app.ui.theme.S08

@Composable
fun ConsoleScreen(onBack: () -> Unit, onExplore: () -> Unit = {}, vm: ConsoleViewModel = hiltViewModel()) {
    val traffic by vm.traffic.collectAsStateWithLifecycle()
    val notice by vm.notice.collectAsStateWithLifecycle()
    var input by remember { mutableStateOf("") }
    val listState = rememberLazyListState()
    val c = S08.colors
    val mono = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace)

    LaunchedEffect(traffic.size) { if (traffic.isNotEmpty()) listState.scrollToItem(traffic.lastIndex) }

    val send = {
        vm.send(input)
        input = ""
    }

    Column(Modifier.fillMaxSize().imePadding()) {
        TopBar("Consola", onBack, action = {
            androidx.compose.material3.TextButton(onClick = onExplore) { Text("Explorador", color = c.accent) }
        })
        Column(Modifier.fillMaxSize().padding(horizontal = 20.dp)) {
            Text(
                "Solo lectura: AT/ST de configuración y modos 01, 03, 07, 09, 0A, 19 y 22. " +
                    "Para explorar un módulo: ATSH7E4 y luego 22F190.",
                style = MaterialTheme.typography.bodySmall,
                color = c.textMuted,
            )
            Spacer(Modifier.height(12.dp))
            LazyColumn(
                Modifier.weight(1f).fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(c.surface).padding(14.dp),
                state = listState,
            ) {
                if (traffic.isEmpty()) item { Text("Sin tráfico todavía.", style = mono, color = c.textMuted) }
                items(traffic) { line ->
                    Text(line, style = mono, color = if (line.startsWith("→")) c.accent else c.text)
                }
            }
            notice?.let {
                Spacer(Modifier.height(8.dp))
                Text(it, style = MaterialTheme.typography.bodySmall, color = c.danger)
            }
            Spacer(Modifier.height(12.dp))
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(50)).background(c.surfaceHigh).padding(start = 20.dp, end = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.weight(1f).padding(vertical = 16.dp)) {
                    if (input.isEmpty()) Text("Comando, por ejemplo 010D", style = mono, color = c.textMuted)
                    BasicTextField(
                        value = input,
                        onValueChange = { input = it.uppercase() },
                        singleLine = true,
                        textStyle = mono.copy(color = c.text),
                        cursorBrush = SolidColor(c.accent),
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters, imeAction = ImeAction.Send),
                        keyboardActions = KeyboardActions(onSend = { send() }),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                Spacer(Modifier.width(8.dp))
                IconButton(
                    onClick = send,
                    modifier = Modifier.size(44.dp).clip(CircleShape).background(c.accent),
                ) {
                    Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Enviar", tint = Color.White, modifier = Modifier.size(20.dp))
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}
