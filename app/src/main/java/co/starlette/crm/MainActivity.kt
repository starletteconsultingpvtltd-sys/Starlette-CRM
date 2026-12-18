package co.starlette.crm

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val Ink = Color(0xFF252344)
private val Muted = Color(0xFF85839B)
private val Violet = Color(0xFF7561E8)
private val Lavender = Color(0xFFEDE9FF)
private val Canvas = Color(0xFFF7F6FC)
private val Teal = Color(0xFF22A995)
private val Coral = Color(0xFFFF8A78)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = android.graphics.Color.rgb(247, 246, 252)
        window.navigationBarColor = android.graphics.Color.rgb(247, 246, 252)
        window.decorView.systemUiVisibility =
            android.view.View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or
            android.view.View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
        setContent { StarletteTheme { CRMApp() } }
    }
}

@Composable
private fun StarletteTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = lightColorScheme(
            primary = Violet, onPrimary = Color.White,
            secondary = Teal, background = Canvas, surface = Color.White,
            onBackground = Ink, onSurface = Ink
        ),
        content = content
    )
}

@Composable
private fun CRMApp() {
    var selected by remember { mutableStateOf("Overview") }
    var role by remember { mutableStateOf("Admin") }
    val nav = if (role == "Caller") listOf("Overview", "My Leads", "Follow-ups", "Performance")
              else if (role == "Team Lead") listOf("Overview", "My Team", "Lead Allocation", "Follow-ups", "Reports")
              else listOf("Overview", "Team", "Projects", "Leads", "Monitoring", "Reports")
    Scaffold(
        containerColor = Canvas,
        bottomBar = {
            NavigationBar(containerColor = Color.White, tonalElevation = 8.dp) {
                nav.take(4).forEach { item ->
                    NavigationBarItem(
                        selected = selected == item,
                        onClick = { selected = item },
                        icon = {
                            Icon(
                                when (item) {
                                    "Overview" -> Icons.Default.Dashboard
                                    "My Leads", "Leads" -> Icons.Default.ContactPage
                                    "Follow-ups" -> Icons.Default.Event
                                    "Team", "My Team" -> Icons.Default.Groups
                                    "Projects" -> Icons.Default.Workspaces
                                    "Monitoring" -> Icons.Default.GraphicEq
                                    else -> Icons.Default.Insights
                                }, contentDescription = item
                            )
                        },
                        label = { Text(item, fontSize = 10.sp) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = Violet, selectedTextColor = Violet,
                            indicatorColor = Lavender, unselectedIconColor = Muted
                        )
                    )
                }
            }
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 18.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Box(
                        modifier = Modifier.size(44.dp).clip(RoundedCornerShape(15.dp))
                            .background(Brush.linearGradient(listOf(Violet, Color(0xFFAA8AF5)))),
                        contentAlignment = Alignment.Center
                    ) { Text("S", color = Color.White, fontSize = 27.sp, fontWeight = FontWeight.ExtraBold) }
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text("STARLETTE", color = Ink, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.4.sp, fontSize = 16.sp)
                        Text("CALL CENTER WORKSPACE", color = Muted, fontSize = 9.sp, letterSpacing = 1.2.sp)
                    }
                    Box(Modifier.size(42.dp).clip(CircleShape).background(Color.White), contentAlignment = Alignment.Center) {
                        Icon(Icons.Default.NotificationsNone, null, tint = Ink)
                    }
                }
            }
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Good day 👋", color = Muted, fontSize = 13.sp)
                        Text("Your workspace", color = Ink, fontSize = 25.sp, fontWeight = FontWeight.Bold)
                    }
                    var expanded by remember { mutableStateOf(false) }
                    Box {
                        Surface(onClick = { expanded = true }, shape = RoundedCornerShape(14.dp), color = Lavender) {
                            Row(Modifier.padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.Person, null, tint = Violet, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(5.dp))
                                Text(role, color = Violet, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                Icon(Icons.Default.ExpandMore, null, tint = Violet)
                            }
                        }
                        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                            listOf("Admin", "Team Lead", "Caller").forEach {
                                DropdownMenuItem(text = { Text(it) }, onClick = { role = it; selected = "Overview"; expanded = false })
                            }
                        }
                    }
                }
            }
            item {
                Box(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp))
                        .background(Brush.linearGradient(listOf(Color(0xFF7160DE), Color(0xFF9C79E9))))
                        .padding(20.dp)
                ) {
                    Column {
                        Text("SHINE LIKE THE STARS", color = Color.White.copy(alpha = .78f), fontSize = 10.sp, letterSpacing = 1.6.sp, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(8.dp))
                        Text("Every conversation
creates an opportunity.", color = Color.White, fontSize = 22.sp, lineHeight = 28.sp, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(15.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Today's activity", color = Color.White.copy(alpha = .85f), fontSize = 12.sp)
                            Spacer(Modifier.weight(1f))
                            Icon(Icons.Default.TrendingUp, null, tint = Color.White, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
            item { SectionTitle("Performance snapshot", "Today") }
            item {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        MetricCard("Total calls", "248", "+12.8%", Icons.Default.Call, Violet, Modifier.weight(1f))
                        MetricCard("Connected", "86", "34.7% rate", Icons.Default.CheckCircle, Teal, Modifier.weight(1f))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        MetricCard("Follow-ups", "32", "12 pending", Icons.Default.EventAvailable, Color(0xFFEC9A42), Modifier.weight(1f))
                        MetricCard("Active callers", "08", "Live now", Icons.Default.Groups, Coral, Modifier.weight(1f))
                    }
                }
            }
            item { SectionTitle("Quick actions", "Manage") }
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    QuickAction(Icons.Default.PersonAddAlt1, "Add team member", "Invite a caller or team lead", Violet)
                    QuickAction(Icons.Default.FolderOpen, "Open projects", "Manage campaigns and lead lists", Teal)
                    QuickAction(Icons.Default.FileDownload, "Export performance", "Download Excel report", Color(0xFFEC9A42))
                }
            }
            item {
                Surface(color = Color.White, shape = RoundedCornerShape(20.dp)) {
                    Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Shield, null, tint = Violet)
                        Spacer(Modifier.width(10.dp))
                        Column {
                            Text("Your workspace is ready to grow", fontWeight = FontWeight.SemiBold, color = Ink, fontSize = 13.sp)
                            Text("Role-based access • Project-wise workflow", color = Muted, fontSize = 11.sp)
                        }
                    }
                }
            }
            item { Text("STARLETTE CRM  •  V1.0", color = Muted, fontSize = 10.sp, modifier = Modifier.fillMaxWidth(), textAlign = androidx.compose.ui.text.style.TextAlign.Center) }
        }
    }
}

@Composable
private fun SectionTitle(title: String, action: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(title, color = Ink, fontWeight = FontWeight.Bold, fontSize = 16.sp, modifier = Modifier.weight(1f))
        Text(action, color = Violet, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun MetricCard(label: String, value: String, detail: String, icon: androidx.compose.ui.graphics.vector.ImageVector, tint: Color, modifier: Modifier = Modifier) {
    Surface(modifier = modifier, color = Color.White, shape = RoundedCornerShape(20.dp), shadowElevation = 1.dp) {
        Column(Modifier.padding(15.dp)) {
            Box(Modifier.size(34.dp).clip(RoundedCornerShape(11.dp)).background(tint.copy(alpha = .12f)), contentAlignment = Alignment.Center) {
                Icon(icon, null, tint = tint, modifier = Modifier.size(18.dp))
            }
            Spacer(Modifier.height(13.dp))
            Text(value, color = Ink, fontSize = 25.sp, fontWeight = FontWeight.Bold)
            Text(label, color = Muted, fontSize = 11.sp)
            Spacer(Modifier.height(7.dp))
            Text(detail, color = tint, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun QuickAction(icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, subtitle: String, tint: Color) {
    Surface(color = Color.White, shape = RoundedCornerShape(17.dp), modifier = Modifier.fillMaxWidth().clickable { }, shadowElevation = 1.dp) {
        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(42.dp).clip(RoundedCornerShape(13.dp)).background(tint.copy(alpha = .12f)), contentAlignment = Alignment.Center) {
                Icon(icon, null, tint = tint)
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(title, color = Ink, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                Text(subtitle, color = Muted, fontSize = 10.sp)
            }
            Icon(Icons.Default.ChevronRight, null, tint = Muted)
        }
    }
}
