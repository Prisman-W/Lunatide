package com.lunatide.app.ui

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.lunatide.app.MainViewModel

@Composable
fun MoonPhase(modifier: Modifier) {
    val clock = animationSeconds()
    Canvas(modifier) {
        val r = size.minDimension / 2
        drawCircle(Foam)
        val circle = Path().apply { addOval(androidx.compose.ui.geometry.Rect(center, r)) }
        val shift = (1.05f - (clock.value / 12f % 1f) * 2.1f) * r * 2
        clipPath(circle) { drawCircle(Deep, r, Offset(center.x + shift, center.y)) }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LoginScreen(vm: MainViewModel) {
    var creating by rememberSaveable { mutableStateOf(false) }
    var selected by rememberSaveable { mutableStateOf("") }
    var name by rememberSaveable { mutableStateOf("") }
    var pin by remember { mutableStateOf("") }
    var rememberMe by rememberSaveable { mutableStateOf(true) }
    val haptic = LocalHapticFeedback.current
    val register = creating || vm.profiles.isEmpty()
    val chosen = vm.profiles.firstOrNull { it.name == selected }?.name ?: vm.profiles.firstOrNull()?.name.orEmpty()

    fun press(key: String) {
        if (vm.authBusy) return
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        pin = when (key) {
            "C" -> ""
            "⌫" -> pin.dropLast(1)
            else -> (pin + key).take(4)
        }
        if (pin.length == 4) {
            if (register) vm.register(name, pin, rememberMe) else vm.login(chosen, pin, rememberMe)
            pin = ""
        }
    }

    Column(
        Modifier.fillMaxSize().systemBarsPadding().imePadding()
            .verticalScroll(rememberScrollState()).padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        MoonPhase(Modifier.size(84.dp).bob(distance = 7f))
        PageTitle("Lunatide")
        if (register) OutlinedTextField(
            name, { name = it.take(14); vm.touch() }, Modifier.fillMaxWidth(),
            label = { Text("Nama panggilan baru") }, singleLine = true,
        ) else {
            Text("Siapa yang mendengarkan?")
            Choices(vm.profiles.map { it.name to it.name }, chosen) { selected = it; pin = "" }
        }
        Text(
            when { vm.authBusy -> "Memeriksa PIN..."; register -> "Buat PIN 4 angka"; else -> "Masukkan PIN" },
        )
        Row(
            Modifier.semantics { contentDescription = "${pin.length} dari 4 angka terisi" }.padding(6.dp),
            horizontalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            repeat(4) { i ->
                val scale by animateDpAsState(if (i < pin.length) 22.dp else 16.dp, spring(dampingRatio = 0.4f, stiffness = 600f), label = "dot")
                Box(Modifier.size(scale).rotate(45f).background(if (i < pin.length) Cyan else Blue))
            }
        }
        listOf(listOf("1", "2", "3"), listOf("4", "5", "6"), listOf("7", "8", "9"), listOf("C", "0", "⌫")).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { key ->
                    Box(
                        Modifier.weight(1f).height(52.dp).springPress { press(key) }.clip(Slant()).background(Blue.copy(alpha = 0.6f)),
                        contentAlignment = Alignment.Center,
                    ) { Text(key, style = MaterialTheme.typography.headlineMedium) }
                }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Switch(rememberMe, { rememberMe = it })
            Text(if (rememberMe) "  Sesi 7 hari" else "  Sesi 30 menit")
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (vm.profiles.isNotEmpty()) SlantButton(if (register) "Kembali" else "+ Profil baru", selected = false) {
                creating = !creating; pin = ""
            }
            SlantButton("Mode tamu") { vm.guest() }
        }
        Text(
            "Profil hanya tersimpan di perangkat ini. Jangan pakai PIN bank atau PIN ponselmu.",
            color = Muted, style = MaterialTheme.typography.bodySmall,
        )
    }
}
