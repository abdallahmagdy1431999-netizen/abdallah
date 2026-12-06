package com.myprogress.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import android.net.Uri
import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private val Bg = Color(0xFF06152F)
private val Panel = Color(0xFF102B50)
private val Blue = Color(0xFF00D6E8)
private val Muted = Color(0xFF9BB2CE)
private val White = Color(0xFFF3F8FF)
private val Green = Color(0xFF35D6C0)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val prefs = getSharedPreferences("my_progress", MODE_PRIVATE)
        setContent { MyProgressApp(prefs) }
    }
}

data class Entry(val title: String, val amount: Double, val currency: String, val type: String, val date: String)
data class Habit(val title: String, val done: Boolean, val rating: Int = 0)
data class Goal(val title: String, val current: Double, val target: Double, val currency: String)

@Composable
fun MyProgressApp(prefs: android.content.SharedPreferences) {
    var tab by remember { mutableStateOf(0) }
    var entries by remember { mutableStateOf(loadEntries(prefs)) }
    var habits by remember { mutableStateOf(loadHabits(prefs)) }
    var worship by remember { mutableStateOf(loadWorship(prefs)) }
    var goals by remember { mutableStateOf(loadGoals(prefs)) }
    var showEntry by remember { mutableStateOf(false) }
    var showHabit by remember { mutableStateOf(false) }
    var showGoal by remember { mutableStateOf(false) }
    var showAccounts by remember { mutableStateOf(false) }
    var showProfile by remember { mutableStateOf(false) }
    var exchange by remember { mutableStateOf(prefs.getFloat("exchange", 13.0f).toDouble()) }
    var rateText by remember { mutableStateOf("1 SAR ≈ ${"%.2f".format(exchange)} EGP") }
    var rateBusy by remember { mutableStateOf(false) }
    val context = LocalContext.current
    var personName by remember { mutableStateOf(prefs.getString("profile_name", "الجندي") ?: "الجندي") }
    var slogan by remember { mutableStateOf((0..2).map { prefs.getString("slogan_$it", listOf("الواجب", "الشرف", "الوطن")[it]) ?: "" }) }
    var photoUri by remember { mutableStateOf(prefs.getString("profile_photo", null)) }
    val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            try { context.contentResolver.takePersistableUriPermission(uri, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION) } catch (_: Exception) { }
            prefs.edit().putString("profile_photo", uri.toString()).apply(); photoUri = uri.toString()
        }
    }
    val income = entries.filter { it.type == "دخل" }.sumOf { it.amount }
    val expense = entries.filter { it.type == "مصروف" }.sumOf { it.amount }
    val doneCount = habits.count { it.done } + worship.count { it.done }
    val totalCount = habits.size + worship.size

    MaterialTheme(colorScheme = darkColorScheme(primary = Blue, background = Bg, surface = Panel, onBackground = White, onSurface = White)) {
        Scaffold(containerColor = Bg, bottomBar = {
            NavigationBar(containerColor = Panel, contentColor = White) {
                listOf("الرئيسية", "عباداتي", "عاداتي", "أموالي", "أهدافي").forEachIndexed { index, label ->
                    val icons = listOf(Icons.Default.Dashboard, Icons.Default.Favorite, Icons.Default.Repeat, Icons.Default.AccountBalanceWallet, Icons.Default.Flag)
                    NavigationBarItem(selected = tab == index, onClick = { tab = index }, icon = { Icon(icons[index], null) }, label = { Text(label, fontSize = 10.sp) }, colors = NavigationBarItemDefaults.colors(selectedIconColor = Blue, selectedTextColor = Blue, indicatorColor = Blue.copy(alpha = .15), unselectedIconColor = Muted, unselectedTextColor = Muted))
                }
            }
        }) { padding ->
            Box(Modifier.fillMaxSize().padding(padding)) {
                when (tab) {
                    0 -> Dashboard(entries, habits + worship, goals, income, expense, doneCount, rateText, personName, slogan, photoUri, onProfile = { showProfile = true }, onAdd = { showEntry = true }, onHabits = { tab = 2 }, onAccounts = { showAccounts = true })
                    1 -> HabitsScreen("عباداتي", "انضباطك في عبادتك", worship, onAdd = { showHabit = true }, onToggle = { i, rating -> worship = worship.toMutableList().also { it[i] = it[i].copy(done = !it[i].done, rating = rating) }; saveWorship(prefs, worship) })
                    2 -> HabitsScreen("عاداتي", "خطوة صغيرة كل يوم", habits, onAdd = { showHabit = true }, onToggle = { i, rating -> habits = habits.toMutableList().also { it[i] = it[i].copy(done = !it[i].done, rating = rating) }; saveHabits(prefs, habits) })
                    3 -> MoneyScreen(entries, onAdd = { showEntry = true }, onAccounts = { showAccounts = true })
                    else -> GoalsScreen(goals, onAdd = { showGoal = true })
                }
            }
        }
        if (showEntry) EntryDialog(onDismiss = { showEntry = false }, onSave = { item -> entries = entries + item; saveEntries(prefs, entries); showEntry = false })
        if (showHabit) HabitAddDialog(defaultCategory = if (tab == 1) "عبادة" else "عادة", onDismiss = { showHabit = false }, onSave = { value, category ->
            if (category == "عبادة") { worship = worship + Habit(value, false); saveWorship(prefs, worship) }
            else { habits = habits + Habit(value, false); saveHabits(prefs, habits) }
            showHabit = false
        })
        if (showGoal) GoalDialog { goal -> goals = goals + goal; saveGoals(prefs, goals); showGoal = false }
        if (showProfile) ProfileDialog(personName, slogan, photoUri, onPickPhoto = { photoPicker.launch(androidx.activity.result.PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }, onSave = { name, words ->
            personName = name; slogan = words
            prefs.edit().putString("profile_name", name).putString("slogan_0", words[0]).putString("slogan_1", words[1]).putString("slogan_2", words[2]).apply()
            showProfile = false
        }, onClose = { showProfile = false })
        if (showAccounts) AccountsDialog(exchange, rateText, rateBusy, onClose = { showAccounts = false }, onManual = { exchange = it; prefs.edit().putFloat("exchange", it.toFloat()).apply(); rateText = "1 SAR ≈ ${"%.2f".format(it)} EGP" }, onFetch = { rateBusy = true })
    }
}

@Composable
fun ScreenTitle(title: String, subtitle: String? = null) {
    Column(Modifier.fillMaxWidth().padding(bottom = 16.dp), horizontalAlignment = Alignment.End) {
        Text(title, color = White, fontSize = 25.sp, fontWeight = FontWeight.Bold)
        if (subtitle != null) Text(subtitle, color = Muted, fontSize = 12.sp)
    }
}

@Composable
fun Dashboard(entries: List<Entry>, habits: List<Habit>, goals: List<Goal>, income: Double, expense: Double, done: Int, rate: String, personName: String, slogan: List<String>, photoUri: String?, onProfile: () -> Unit, onAdd: () -> Unit, onHabits: () -> Unit, onAccounts: () -> Unit) {
    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 18.dp), contentPadding = PaddingValues(top = 18.dp, bottom = 22.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        item {
            Card(colors = CardDefaults.cardColors(containerColor = Panel), shape = RoundedCornerShape(22.dp), modifier = Modifier.fillMaxWidth().clickable { onProfile() }) {
                Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Settings, "الملف الشخصي", tint = Blue, modifier = Modifier.clickable { onProfile() }.size(24.dp))
                    Spacer(Modifier.weight(1f))
                    Column(horizontalAlignment = Alignment.End) {
                        Text("جندي احتياط", color = White, fontSize = 23.sp, fontWeight = FontWeight.Black)
                        Text("تحت الطلب", color = Blue, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        Text("أهلاً يا $personName 🫡", color = Muted, fontSize = 13.sp)
                        Text(slogan.joinToString(" • "), color = Color(0xFFE5C16B), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                    Spacer(Modifier.width(12.dp))
                    ProfileAvatar(photoUri)
                }
            }
        }
        item {
            Card(colors = CardDefaults.cardColors(containerColor = Panel), shape = RoundedCornerShape(22.dp)) {
                Column(Modifier.fillMaxWidth().padding(18.dp), horizontalAlignment = Alignment.End) {
                    Text("ملخص المهمة اليومية", color = Muted, fontSize = 13.sp)
                    Spacer(Modifier.height(8.dp))
                    Text("${if (habits.isEmpty()) 0 else done * 100 / habits.size}%", color = Blue, fontSize = 30.sp, fontWeight = FontWeight.Bold)
                    LinearProgressIndicator(progress = { if (habits.isEmpty()) 0f else done.toFloat() / habits.size }, modifier = Modifier.fillMaxWidth().height(8.dp), color = Green, trackColor = Bg)
                    Spacer(Modifier.height(8.dp)); Text("تم إنجاز $done من ${habits.size} بند", color = Muted, fontSize = 11.sp)
                }
            }
        }
        item { Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { StatCard("الإنجازات", "$done / ${habits.size}", Icons.Default.CheckCircle, Modifier.weight(1f)); StatCard("الأهداف", "${goals.size} أهداف", Icons.Default.Flag, Modifier.weight(1f)) } }
        item { HabitsAnalyticsCard(habits) }
        item { Card(colors = CardDefaults.cardColors(containerColor = Panel), shape = RoundedCornerShape(18.dp), modifier = Modifier.fillMaxWidth().clickable { onAccounts() }) { Row(Modifier.fillMaxWidth().padding(15.dp), verticalAlignment = Alignment.CenterVertically) { Icon(Icons.Default.ChevronLeft, null, tint = Muted); Spacer(Modifier.weight(1f)); Column(horizontalAlignment = Alignment.End) { Text("العملات والحسابات", color = White, fontWeight = FontWeight.SemiBold); Text(rate, color = Muted, fontSize = 12.sp) }; Spacer(Modifier.width(10.dp)); Icon(Icons.Default.CurrencyExchange, null, tint = Blue) } } }
        item { Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) { Text("إضافة حركة", color = Blue, modifier = Modifier.clickable { onAdd() }); Spacer(Modifier.weight(1f)); Text("مركز القيادة", color = White, fontWeight = FontWeight.Bold, fontSize = 18.sp) } }
        item { Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) { ActionTile("تسجيل دخل", Icons.Default.AddCircle, Modifier.weight(1f), onAdd); ActionTile("تسجيل مصروف", Icons.Default.RemoveCircle, Modifier.weight(1f), onAdd); ActionTile("العادات", Icons.Default.TaskAlt, Modifier.weight(1f), onHabits) } }
        item { Card(colors = CardDefaults.cardColors(containerColor = Panel), shape = RoundedCornerShape(18.dp)) { Column(Modifier.fillMaxWidth().padding(16.dp), horizontalAlignment = Alignment.End) { Text("الموقف المالي المسجل", color = Muted, fontSize = 12.sp); Text(money(income - expense), color = White, fontSize = 24.sp, fontWeight = FontWeight.Bold); Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { MiniMetric("الدخل", money(income), Green, Modifier.weight(1f)); MiniMetric("المصروفات", money(expense), Color(0xFFFF718A), Modifier.weight(1f)) } } } }
        item { Text("آخر الحركات", color = White, fontWeight = FontWeight.Bold, fontSize = 18.sp) }
        if (entries.isEmpty()) item { EmptyCard("لسه مفيش حركات مالية", "ابدأ بتسجيل أول دخل أو مصروف") }
        items(entries.takeLast(4).reversed()) { EntryRow(it) }
    }
}

@Composable fun HabitsAnalyticsCard(habits: List<Habit>) {
    val completed = habits.count { it.done }
    val percent = if (habits.isEmpty()) 0 else completed * 100 / habits.size
    val rated = habits.filter { it.rating > 0 }
    val average = if (rated.isEmpty()) 0.0 else rated.map { it.rating }.average()
    Card(colors = CardDefaults.cardColors(containerColor = Panel), shape = RoundedCornerShape(18.dp), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth().padding(16.dp), horizontalAlignment = Alignment.End) {
            Text("إحصائيات الأداء", color = White, fontWeight = FontWeight.Bold, fontSize = 17.sp)
            Spacer(Modifier.height(5.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MiniMetric("متوسط التقييم", if (rated.isEmpty()) "—" else String.format(Locale.US, "%.1f/5", average), Color(0xFFE5C16B), Modifier.weight(1f))
                MiniMetric("نسبة الإنجاز", "$percent%", Green, Modifier.weight(1f))
            }
            Spacer(Modifier.height(12.dp))
            Text("مخطط إنجاز البنود", color = Muted, fontSize = 12.sp)
            habits.take(6).forEach { habit ->
                Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(if (habit.done) "مكتمل" else "متبقي", color = if (habit.done) Green else Muted, fontSize = 10.sp)
                    Spacer(Modifier.width(8.dp))
                    Box(Modifier.weight(1f).height(8.dp).background(Bg, RoundedCornerShape(8.dp))) {
                        if (habit.done) Box(Modifier.fillMaxWidth().height(8.dp).background(Green, RoundedCornerShape(8.dp)))
                    }
                    Spacer(Modifier.width(8.dp)); Text(habit.title, color = White, fontSize = 11.sp)
                }
            }
            if (habits.isEmpty()) Text("أضف عباداتك وعاداتك لبدء الإحصائيات", color = Muted, fontSize = 11.sp)
        }
    }
}

@Composable fun MiniMetric(label: String, value: String, color: Color, modifier: Modifier) { Column(modifier.background(Bg, RoundedCornerShape(14.dp)).padding(12.dp), horizontalAlignment = Alignment.End) { Text(label, color = Muted, fontSize = 11.sp); Text(value, color = color, fontWeight = FontWeight.Bold, fontSize = 16.sp) } }
@Composable fun StatCard(label: String, value: String, icon: androidx.compose.ui.graphics.vector.ImageVector, modifier: Modifier) { Card(modifier, colors = CardDefaults.cardColors(containerColor = Panel), shape = RoundedCornerShape(18.dp)) { Column(Modifier.padding(15.dp).fillMaxWidth(), horizontalAlignment = Alignment.End) { Icon(icon, null, tint = Blue); Spacer(Modifier.height(12.dp)); Text(value, color = White, fontSize = 20.sp, fontWeight = FontWeight.Bold); Text(label, color = Muted, fontSize = 12.sp) } } }
@Composable fun ActionTile(label: String, icon: androidx.compose.ui.graphics.vector.ImageVector, modifier: Modifier, onClick: () -> Unit) { Card(modifier.clickable { onClick() }, colors = CardDefaults.cardColors(containerColor = Panel), shape = RoundedCornerShape(15.dp)) { Column(Modifier.fillMaxWidth().padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally) { Icon(icon, null, tint = Blue); Spacer(Modifier.height(6.dp)); Text(label, color = White, fontSize = 11.sp) } } }

@Composable fun HabitsScreen(title: String, subtitle: String, habits: List<Habit>, onAdd: () -> Unit, onToggle: (Int, Int) -> Unit) {
    var pendingIndex by remember { mutableStateOf<Int?>(null) }
    var rating by remember { mutableIntStateOf(5) }
    Column(Modifier.fillMaxSize().padding(18.dp)) {
        ScreenTitle(title, subtitle)
        Button(onClick = onAdd, modifier = Modifier.fillMaxWidth(), colors = ButtonDefaults.buttonColors(containerColor = Blue)) { Icon(Icons.Default.Add, null); Spacer(Modifier.width(8.dp)); Text("إضافة بند جديد") }
        Spacer(Modifier.height(14.dp))
        val done = habits.count { it.done }
        Card(colors = CardDefaults.cardColors(containerColor = Panel), shape = RoundedCornerShape(18.dp), modifier = Modifier.fillMaxWidth()) { Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) { Text("${if (habits.isEmpty()) 0 else done * 100 / habits.size}%", color = Blue, fontSize = 25.sp, fontWeight = FontWeight.Bold); Spacer(Modifier.weight(1f)); Column(horizontalAlignment = Alignment.End) { Text("إنجاز اليوم", color = White, fontWeight = FontWeight.Bold); Text("$done من ${habits.size} بنود", color = Muted, fontSize = 12.sp) } } }
        Spacer(Modifier.height(12.dp))
        if (habits.isEmpty()) EmptyCard("القائمة فارغة", "أضف أول بند وابدأ تسجيل التزامك")
        LazyColumn(verticalArrangement = Arrangement.spacedBy(9.dp)) { items(habits.size) { i -> Card(colors = CardDefaults.cardColors(containerColor = Panel), shape = RoundedCornerShape(15.dp), modifier = Modifier.fillMaxWidth().clickable { if (habits[i].done) onToggle(i, 0) else { rating = 5; pendingIndex = i } }) { Row(Modifier.padding(15.dp), verticalAlignment = Alignment.CenterVertically) { Checkbox(checked = habits[i].done, onCheckedChange = { if (habits[i].done) onToggle(i, 0) else { rating = 5; pendingIndex = i } }, colors = CheckboxDefaults.colors(checkedColor = Green)); Spacer(Modifier.weight(1f)); Column(horizontalAlignment = Alignment.End) { Text(habits[i].title, color = White); if (habits[i].done && habits[i].rating > 0) Text("تقييمك: ${habits[i].rating}/5", color = Color(0xFFE5C16B), fontSize = 10.sp) }; Spacer(Modifier.width(10.dp)); Icon(if (habits[i].done) Icons.Default.Verified else Icons.Default.RadioButtonUnchecked, null, tint = if (habits[i].done) Green else Blue) } } } }
        if (pendingIndex != null) AlertDialog(onDismissRequest = { pendingIndex = null }, containerColor = Panel, title = { Text("قيّم إنجازك", color = White) }, text = { Column(horizontalAlignment = Alignment.End) { Text("إيه تقييمك لأدائك في ${habits[pendingIndex!!].title}؟", color = Muted); Text("$rating من 5", color = Blue, fontWeight = FontWeight.Bold); Slider(value = rating.toFloat(), onValueChange = { rating = it.toInt().coerceIn(1, 5) }, valueRange = 1f..5f, steps = 3) } }, confirmButton = { TextButton(onClick = { onToggle(pendingIndex!!, rating); pendingIndex = null }) { Text("تسجيل الإنجاز") } }, dismissButton = { TextButton(onClick = { pendingIndex = null }) { Text("إلغاء") } })
    }
}

@Composable fun MoneyScreen(entries: List<Entry>, onAdd: () -> Unit, onAccounts: () -> Unit) {
    val income = entries.filter { it.type == "دخل" }.sumOf { it.amount }; val expense = entries.filter { it.type == "مصروف" }.sumOf { it.amount }
    Column(Modifier.fillMaxSize().padding(18.dp)) {
        ScreenTitle("أموالي", "تابع دخلك ومصروفاتك ببساطة")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { Button(onClick = onAdd, modifier = Modifier.weight(1f), colors = ButtonDefaults.buttonColors(containerColor = Blue)) { Icon(Icons.Default.Add, null); Text("إضافة حركة") }; OutlinedButton(onClick = onAccounts, modifier = Modifier.weight(1f)) { Icon(Icons.Default.AccountBalance, null); Text("الحسابات") } }
        Spacer(Modifier.height(14.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { MiniMetric("الدخل المسجل", money(income), Green, Modifier.weight(1f)); MiniMetric("المصروفات", money(expense), Color(0xFFFF718A), Modifier.weight(1f)) }
        Spacer(Modifier.height(18.dp)); Text("سجل الحركات", color = White, fontSize = 18.sp, fontWeight = FontWeight.Bold); Spacer(Modifier.height(8.dp))
        if (entries.isEmpty()) EmptyCard("لا توجد حركات حتى الآن", "اضغط إضافة حركة لتسجيل أول عملية") else LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) { items(entries.reversed()) { EntryRow(it) } }
    }
}

@Composable fun EntryRow(entry: Entry) { Card(colors = CardDefaults.cardColors(containerColor = Panel), shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth()) { Row(Modifier.padding(13.dp), verticalAlignment = Alignment.CenterVertically) { Text("${if (entry.type == "دخل") "+" else "−"}${"%.2f".format(entry.amount)} ${entry.currency}", color = if (entry.type == "دخل") Green else Color(0xFFFF718A), fontWeight = FontWeight.Bold); Spacer(Modifier.weight(1f)); Column(horizontalAlignment = Alignment.End) { Text(entry.title, color = White); Text("${entry.type} • ${entry.date}", color = Muted, fontSize = 10.sp) } } } }

@Composable fun GoalsScreen(goals: List<Goal>, onAdd: () -> Unit) {
    Column(Modifier.fillMaxSize().padding(18.dp)) { ScreenTitle("أهدافي", "خلي لكل هدف خطة واضحة")
        Button(onClick = onAdd, modifier = Modifier.fillMaxWidth(), colors = ButtonDefaults.buttonColors(containerColor = Blue)) { Icon(Icons.Default.Add, null); Text("إضافة هدف") }
        Spacer(Modifier.height(14.dp))
        if (goals.isEmpty()) EmptyCard("لسه مفيش أهداف", "أضف هدفك الأول وحدد المبلغ أو النتيجة اللي عايز توصل لها")
        LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) { items(goals) { goal -> val p = if (goal.target <= 0) 0f else (goal.current / goal.target).toFloat().coerceIn(0f, 1f); Card(colors = CardDefaults.cardColors(containerColor = Panel), shape = RoundedCornerShape(17.dp), modifier = Modifier.fillMaxWidth()) { Column(Modifier.padding(16.dp), horizontalAlignment = Alignment.End) { Text(goal.title, color = White, fontWeight = FontWeight.Bold); Spacer(Modifier.height(8.dp)); Text("${goal.current} / ${goal.target} ${goal.currency}", color = Muted, fontSize = 12.sp); Spacer(Modifier.height(8.dp)); LinearProgressIndicator(progress = { p }, modifier = Modifier.fillMaxWidth().height(8.dp), color = Blue, trackColor = Bg); Text("${(p * 100).toInt()}%", color = Blue, fontSize = 12.sp) } } } }
    }
}

@Composable fun EmptyCard(title: String, subtitle: String) { Card(colors = CardDefaults.cardColors(containerColor = Panel), shape = RoundedCornerShape(18.dp), modifier = Modifier.fillMaxWidth()) { Column(Modifier.fillMaxWidth().padding(22.dp), horizontalAlignment = Alignment.CenterHorizontally) { Icon(Icons.Default.Inbox, null, tint = Muted, modifier = Modifier.size(30.dp)); Spacer(Modifier.height(8.dp)); Text(title, color = White, fontWeight = FontWeight.Bold); Text(subtitle, color = Muted, fontSize = 12.sp, textAlign = TextAlign.Center) } } }

@Composable fun ProfileAvatar(photoUri: String?) {
    val context = LocalContext.current
    val bitmap = remember(photoUri) { try { photoUri?.let { Uri.parse(it) }?.let { uri -> context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) } } } catch (_: Exception) { null } }
    if (bitmap != null) Image(bitmap.asImageBitmap(), contentDescription = "الصورة الشخصية", modifier = Modifier.size(54.dp).clip(CircleShape))
    else Box(Modifier.size(54.dp).background(Bg, CircleShape), contentAlignment = Alignment.Center) { Icon(Icons.Default.Person, null, tint = Blue, modifier = Modifier.size(30.dp)) }
}

@Composable fun ProfileDialog(name: String, words: List<String>, photoUri: String?, onPickPhoto: () -> Unit, onSave: (String, List<String>) -> Unit, onClose: () -> Unit) {
    var n by remember { mutableStateOf(name) }; var w1 by remember { mutableStateOf(words.getOrElse(0) { "الواجب" }) }; var w2 by remember { mutableStateOf(words.getOrElse(1) { "الشرف" }) }; var w3 by remember { mutableStateOf(words.getOrElse(2) { "الوطن" }) }
    AlertDialog(onDismissRequest = onClose, containerColor = Panel, title = { Text("ملف الجندي وشعاره", color = White) }, text = { Column(verticalArrangement = Arrangement.spacedBy(8.dp), horizontalAlignment = Alignment.End) {
        Text("جندي احتياط • تحت الطلب", color = Blue, fontWeight = FontWeight.Bold)
        OutlinedTextField(n, { n = it }, label = { Text("اسمك") }, singleLine = true)
        OutlinedButton(onClick = onPickPhoto, modifier = Modifier.fillMaxWidth()) { Icon(Icons.Default.AddAPhoto, null); Spacer(Modifier.width(8.dp)); Text(if (photoUri == null) "اختيار صورة من الهاتف" else "تغيير الصورة من الهاتف") }
        Text("اختر شعارك من 3 كلمات", color = White, fontWeight = FontWeight.Bold)
        OutlinedTextField(w1, { w1 = it }, label = { Text("الكلمة الأولى") }, singleLine = true)
        OutlinedTextField(w2, { w2 = it }, label = { Text("الكلمة الثانية") }, singleLine = true)
        OutlinedTextField(w3, { w3 = it }, label = { Text("الكلمة الثالثة") }, singleLine = true)
        Text("${w1.ifBlank { "…" }} • ${w2.ifBlank { "…" }} • ${w3.ifBlank { "…" }}", color = Color(0xFFE5C16B), fontWeight = FontWeight.Bold)
    } }, confirmButton = { TextButton(onClick = { if (n.isNotBlank() && w1.isNotBlank() && w2.isNotBlank() && w3.isNotBlank()) onSave(n, listOf(w1.trim(), w2.trim(), w3.trim())) }) { Text("حفظ") } }, dismissButton = { TextButton(onClick = onClose) { Text("إغلاق") } })
}

@Composable fun HabitAddDialog(defaultCategory: String, onDismiss: () -> Unit, onSave: (String, String) -> Unit) {
    var value by remember { mutableStateOf("") }; var category by remember { mutableStateOf(defaultCategory) }
    AlertDialog(onDismissRequest = onDismiss, containerColor = Panel, title = { Text("إضافة بند جديد", color = White) }, text = { Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(value, { value = it }, label = { Text("الاسم") }, singleLine = true)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { FilterChip(category == "عبادة", { category = "عبادة" }, label = { Text("عبادة") }); FilterChip(category == "عادة", { category = "عادة" }, label = { Text("عادة شخصية") }) }
    } }, confirmButton = { TextButton(onClick = { if (value.isNotBlank()) onSave(value.trim(), category) }) { Text("إضافة") } }, dismissButton = { TextButton(onClick = onDismiss) { Text("إلغاء") } })
}

@Composable fun EntryDialog(onDismiss: () -> Unit, onSave: (Entry) -> Unit) {
    var title by remember { mutableStateOf("") }; var amount by remember { mutableStateOf("") }; var type by remember { mutableStateOf("مصروف") }; var currency by remember { mutableStateOf("SAR") }
    AlertDialog(onDismissRequest = onDismiss, containerColor = Panel, title = { Text("إضافة حركة مالية", color = White) }, text = { Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(title, { title = it }, label = { Text("البيان") }, singleLine = true)
        OutlinedTextField(amount, { amount = it }, label = { Text("المبلغ") }, singleLine = true)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) { FilterChip(type == "مصروف", { type = "مصروف" }, label = { Text("مصروف") }); FilterChip(type == "دخل", { type = "دخل" }, label = { Text("دخل") }) }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) { FilterChip(currency == "SAR", { currency = "SAR" }, label = { Text("ريال سعودي") }); FilterChip(currency == "EGP", { currency = "EGP" }, label = { Text("جنيه مصري") }) }
    } }, confirmButton = { TextButton(onClick = { val n = amount.toDoubleOrNull(); if (title.isNotBlank() && n != null && n > 0) onSave(Entry(title, n, currency, type, SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date()))) }) { Text("حفظ") } }, dismissButton = { TextButton(onClick = onDismiss) { Text("إلغاء") } })
}

@Composable fun SimpleTextDialog(title: String, hint: String, onSave: (String) -> Unit) { var value by remember { mutableStateOf("") }; AlertDialog(onDismissRequest = {}, containerColor = Panel, title = { Text(title, color = White) }, text = { OutlinedTextField(value, { value = it }, label = { Text(hint) }, singleLine = true) }, confirmButton = { TextButton(onClick = { if (value.isNotBlank()) onSave(value) }) { Text("حفظ") } }) }
@Composable fun GoalDialog(onSave: (Goal) -> Unit) { var title by remember { mutableStateOf("") }; var target by remember { mutableStateOf("") }; var current by remember { mutableStateOf("0") }; var currency by remember { mutableStateOf("SAR") }; AlertDialog(onDismissRequest = {}, containerColor = Panel, title = { Text("هدف جديد", color = White) }, text = { Column(verticalArrangement = Arrangement.spacedBy(7.dp)) { OutlinedTextField(title, { title = it }, label = { Text("اسم الهدف") }); OutlinedTextField(target, { target = it }, label = { Text("القيمة المستهدفة") }); OutlinedTextField(current, { current = it }, label = { Text("المبلغ المحقق") }); Row { FilterChip(currency == "SAR", { currency = "SAR" }, label = { Text("SAR") }); FilterChip(currency == "EGP", { currency = "EGP" }, label = { Text("EGP") }) } } }, confirmButton = { TextButton(onClick = { val t = target.toDoubleOrNull(); val c = current.toDoubleOrNull(); if (title.isNotBlank() && t != null && t > 0 && c != null) onSave(Goal(title, c, t, currency)) }) { Text("حفظ") } }, dismissButton = { TextButton(onClick = {}) { Text("إغلاق") } }) }

@Composable fun AccountsDialog(rate: Double, rateText: String, busy: Boolean, onClose: () -> Unit, onManual: (Double) -> Unit, onFetch: () -> Unit) { var value by remember { mutableStateOf("${"%.2f".format(rate)}") }; AlertDialog(onDismissRequest = onClose, containerColor = Panel, title = { Text("العملات وسعر الصرف", color = White) }, text = { Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { Text("$rateText", color = Blue); Text("سعر تقريبي قابل للتعديل. الحسابات تحتفظ بعملتها الأصلية.", color = Muted, fontSize = 12.sp); OutlinedTextField(value, { value = it }, label = { Text("كم جنيه مصري مقابل 1 ريال؟") }); Text("التحديث التلقائي من الإنترنت سيُفعّل في المرحلة التالية.", color = Muted, fontSize = 11.sp) } }, confirmButton = { TextButton(onClick = { value.toDoubleOrNull()?.takeIf { it > 0 }?.let(onManual); onClose() }) { Text("حفظ السعر") } }, dismissButton = { TextButton(onClick = onClose) { Text("إغلاق") } }) }

private fun money(v: Double) = String.format(Locale.US, "%,.2f", v)
private fun loadEntries(p: android.content.SharedPreferences): List<Entry> = try { val a = JSONArray(p.getString("entries", "[]")); (0 until a.length()).map { val o = a.getJSONObject(it); Entry(o.getString("title"), o.getDouble("amount"), o.getString("currency"), o.getString("type"), o.getString("date")) } } catch (_: Exception) { emptyList() }
private fun saveEntries(p: android.content.SharedPreferences, list: List<Entry>) { val a = JSONArray(); list.forEach { a.put(JSONObject().put("title", it.title).put("amount", it.amount).put("currency", it.currency).put("type", it.type).put("date", it.date)) }; p.edit().putString("entries", a.toString()).apply() }
private fun loadHabits(p: android.content.SharedPreferences): List<Habit> = try { val a = JSONArray(p.getString("habits", "[]")); (0 until a.length()).map { val o = a.getJSONObject(it); Habit(o.getString("title"), o.getBoolean("done"), o.optInt("rating", 0)) } } catch (_: Exception) { emptyList() }
private fun saveHabits(p: android.content.SharedPreferences, list: List<Habit>) { val a = JSONArray(); list.forEach { a.put(JSONObject().put("title", it.title).put("done", it.done).put("rating", it.rating)) }; p.edit().putString("habits", a.toString()).apply() }
private fun loadWorship(p: android.content.SharedPreferences): List<Habit> {
    if (!p.contains("worship_habits")) {
        val defaults = listOf("صلاة الفجر", "صلاة الظهر", "صلاة العصر", "صلاة المغرب", "صلاة العشاء", "أذكار الصباح", "أذكار المساء", "قراءة القرآن", "الورد اليومي").map { Habit(it, false) }
        saveWorship(p, defaults)
        return defaults
    }
    return try { val a = JSONArray(p.getString("worship_habits", "[]")); (0 until a.length()).map { val o = a.getJSONObject(it); Habit(o.getString("title"), o.getBoolean("done"), o.optInt("rating", 0)) } } catch (_: Exception) { emptyList() }
}
private fun saveWorship(p: android.content.SharedPreferences, list: List<Habit>) { val a = JSONArray(); list.forEach { a.put(JSONObject().put("title", it.title).put("done", it.done).put("rating", it.rating)) }; p.edit().putString("worship_habits", a.toString()).apply() }
private fun loadGoals(p: android.content.SharedPreferences): List<Goal> = try { val a = JSONArray(p.getString("goals", "[]")); (0 until a.length()).map { val o = a.getJSONObject(it); Goal(o.getString("title"), o.getDouble("current"), o.getDouble("target"), o.getString("currency")) } } catch (_: Exception) { emptyList() }
private fun saveGoals(p: android.content.SharedPreferences, list: List<Goal>) { val a = JSONArray(); list.forEach { a.put(JSONObject().put("title", it.title).put("current", it.current).put("target", it.target).put("currency", it.currency)) }; p.edit().putString("goals", a.toString()).apply() }
