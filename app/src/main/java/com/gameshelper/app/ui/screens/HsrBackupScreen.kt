package com.gameshelper.app.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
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
import com.gameshelper.app.ui.components.EditorialCard
import com.gameshelper.app.ui.components.GroupLabel
import com.gameshelper.app.ui.components.Hairline
import com.gameshelper.app.ui.components.PageHeading
import com.gameshelper.app.ui.components.ScreenTopBar
import com.gameshelper.app.ui.components.pagePadding
import com.gameshelper.app.ui.theme.Accent
import com.gameshelper.app.ui.theme.AppBg
import com.gameshelper.app.ui.theme.AppBorder
import com.gameshelper.app.ui.theme.AppSurface
import com.gameshelper.app.ui.theme.Danger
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

    LazyColumn(
        modifier = Modifier.fillMaxSize().background(AppBg),
        contentPadding = PaddingValues(top = 4.dp, bottom = 32.dp)
    ) {
        item { ScreenTopBar("存档管理", onBack = onBack) }
        item {
            Column(Modifier.pagePadding()) {
                PageHeading("BACKUP", "存档管理", "把角色、遗器、编队与行动轴打包带走。")
                Spacer(Modifier.height(18.dp))
                GroupLabel("当前存档")
                EditorialCard(radius = 15.dp) {
                    val stats = listOf(
                        "角色" to rosterStore.characters.size,
                        "遗器" to rosterStore.relics.size,
                        "光锥" to rosterStore.lightcones.size,
                        "编队" to teamStore.teams.size,
                        "行动轴" to axisSaveStore.items.size
                    )
                    stats.chunked(3).forEachIndexed { rowIdx, row ->
                        Row(Modifier.fillMaxWidth()) {
                            row.forEach { (label, count) ->
                                Column(
                                    Modifier.weight(1f).padding(vertical = 13.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Text("$count", color = TextPrimary, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                                    Spacer(Modifier.height(2.dp))
                                    Text(label, color = TextSecondary, fontSize = 11.sp)
                                }
                            }
                            if (row.size < 3) repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                        }
                        if (rowIdx == 0) Hairline()
                    }
                }
                Spacer(Modifier.height(18.dp))
                GroupLabel("备份与恢复")
                EditorialCard(radius = 15.dp) {
                    Text(
                        "导出为一个 JSON 文件保存；换手机或重装后在「导入存档」选择该文件即可恢复。导入会覆盖当前存档。",
                        color = TextSecondary, fontSize = 12.sp, lineHeight = 18.sp,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 13.dp)
                    )
                    Hairline()
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = { exportLauncher.launch("hsr-toolbox-backup.json") },
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = Accent, contentColor = Color.White),
                            modifier = Modifier.fillMaxWidth().heightIn(min = 46.dp)
                        ) { Text("导出存档", fontSize = 14.sp, fontWeight = FontWeight.Medium) }
                        OutlinedButton(
                            onClick = { importLauncher.launch(arrayOf("application/json", "text/plain", "*/*")) },
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, AppBorder),
                            colors = ButtonDefaults.outlinedButtonColors(containerColor = AppSurface, contentColor = TextPrimary),
                            modifier = Modifier.fillMaxWidth().heightIn(min = 46.dp)
                        ) { Text("导入存档", fontSize = 14.sp, fontWeight = FontWeight.Medium) }
                    }
                }
                msg?.let {
                    Spacer(Modifier.height(12.dp))
                    Text(
                        it,
                        color = if (ok) Green else Danger,
                        fontSize = 13.sp,
                        lineHeight = 20.sp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(AppSurface, RoundedCornerShape(12.dp))
                            .padding(horizontal = 13.dp, vertical = 10.dp)
                    )
                }
            }
        }
    }
}
