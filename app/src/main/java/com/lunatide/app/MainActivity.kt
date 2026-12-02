package com.lunatide.app

import android.Manifest
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.sp
import com.lunatide.app.ui.AppRoot
import com.lunatide.app.ui.LunatideTheme

class MainActivity : ComponentActivity() {
    private val vm: MainViewModel by viewModels()
    private val notifications = registerForActivityResult(ActivityResultContracts.RequestPermission()) {}

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (Build.VERSION.SDK_INT >= 33 && savedInstanceState == null) {
            notifications.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        val crash = if (savedInstanceState == null) CrashReport.take(this) else null
        setContent {
            LunatideTheme {
                AppRoot(vm)
                var report by remember { mutableStateOf(crash) }
                val clipboard = LocalClipboardManager.current
                report?.let { text ->
                    AlertDialog(
                        onDismissRequest = { report = null },
                        title = { Text("Lunatide sempat berhenti") },
                        text = {
                            Column(Modifier.verticalScroll(rememberScrollState())) {
                                Text("Screenshot layar ini dan kirim ke pembuat aplikasi.")
                                Text(text, fontSize = 10.sp, lineHeight = 13.sp)
                            }
                        },
                        confirmButton = { TextButton({ clipboard.setText(AnnotatedString(text)) }) { Text("Salin") } },
                        dismissButton = { TextButton({ report = null }) { Text("Tutup") } },
                    )
                }
            }
        }
    }
}
