package com.gameshelper.app.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gameshelper.app.hsr.AxisSaveStore
import com.gameshelper.app.hsr.BackupManager
import com.gameshelper.app.hsr.RosterStore
import com.gameshelper.app.hsr.TeamStore
import com.gameshelper.app.ui.components.ScreenTopBar
import com.gameshelper.app.ui.theme.Accent
import com.gameshelper.app.ui.theme.Dim
import com.gameshelper.app.ui.theme.Green
import com.gameshelper.app.ui.theme.TextPrimary
import com.gameshelper.app.ui.theme.TextSecondary

@Composable
fun BackupScreen(
    rosterStore: RosterStore,
    teamStore: TeamStore,
    axisSaveStore: AxisSaveStore,
    onBack: () -> Unit
) {
    val ctx = LocalContext.current
    var msg by remember { mutableStateOf<String?>(null) }
    var ok by remember { mutableStateOf(false) }

    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) {
            runCatching {
                val txt = BackupManager.export(rosterStore, teamStore, axisSaveStore)
                ctx.contentResolver.openOutputStream(uri)?.use { it.write(txt.toByteArray(Charsets.UTF_8)) }
            }.onSuccess { ok = true; msg = "已导出存档备份：${uri.lastPathSegment ?: "文件"}" }
                .onFailure { ok = false; msg = "导出失败：${it.message}" }
        }
    }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            runCatching {
                ctx.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() } ?: ""
            }.onSuccess { txt ->
                val r = BackupManager.import(txt, rosterStore, teamStore, axisSaveStore)
                ok = r.startsWith("导入完成"); msg = r
            }.onFailure { ok = false; msg = "读取文件失败：${it.message}" }
        }
    }

    Column(Modifier.fillMaxWidth()) {
        ScreenTopBar("存档管理", onBack = onBack)
        Column(Modifier.padding(horizontal = 20.dp)) {
            Text("存档备份", color = TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(6.dp))
            Text(
                "把「角色 + 遗器库 + 光锥库 + 编队 + 行动轴」打包成一个 JSON 文件导出保存；换手机或重装后在「导入存档」选这个文件即可恢复（会覆盖当前存档）。",
                color = TextSecondary, fontSize = 13.sp, lineHeight = 20.sp
            )
            Spacer(Modifier.height(8.dp))
            Text(
                "当前存档：角色 ${rosterStore.characters.size} 名 · 遗器 ${rosterStore.relics.size} 件 · 光锥 ${rosterStore.lightcones.size} 把 · 编队 ${teamStore.teams.size} 支 · 轴 ${axisSaveStore.items.size} 份",
                color = Dim, fontSize = 12.sp
            )
            Spacer(Modifier.height(18.dp))
            Row {
                Button(
                    onClick = { exportLauncher.launch("hsr-toolbox-backup.json") },
                    shape = androidx.compose.foundation.shape.RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Accent, contentColor = Color.White)
                ) { Text("导出存档", fontSize = 14.sp) }
                Spacer(Modifier.weight(1f))
                TextButton(onClick = { importLauncher.launch(arrayOf("application/json", "text/plain", "*/*")) }) {
                    Text("导入存档", color = Accent, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                }
            }
            msg?.let {
                Spacer(Modifier.height(12.dp))
                Text(it, color = if (ok) Green else com.gameshelper.app.ui.theme.Danger, fontSize = 13.sp, lineHeight = 20.sp)
            }
        }
    }
}
