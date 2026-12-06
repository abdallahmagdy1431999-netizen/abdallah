package com.myprogress.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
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
data class Habit(val title: String, val done: Boolean)
data class Goal(val title: String, val current: Double, val target: Double, val currency: String)

@Composable
fun MyProgressApp(prefs: android.content.SharedPreferences) {
    var tab by remember { mutableStateOf(0) }
    var entries by remember { mutableStateOf(loadEntries(prefs)) }
    var habits by remember { mutableStateOf(loadHabits(prefs)) }
    var goals by remember { mutableStateOf(loadGoals(prefs)) }
    var showEntry by remember { mutableStateOf(false) }
    var showHabit by remember { mutableStateOf(false) }
    var showGoal by remember { mutableStateOf(false) }
    var showAccounts by remember { mutableStateOf(false) }
    var exchange by remember { mutableStateOf(prefs.getFloat("exchange", 13.0f).toDouble()) }
    var rateText by remember { mutableStateOf("1 SAR ≈ ${"%.2f".format(exchange)} EGP") }
    var rateBusy by remember { mutableStateOf(false) }
    val today = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
    val income = entries.filter { it.type == "دخل" }.sumOf { it.amount }
    val expense = entries.filter { it.type == "مصروف" }.sumOf { it.amount }
    val doneCount = habits.count { it.done }

    MaterialTheme(colorScheme = darkColorScheme(primary = Blue, background = Bg, surface = Panel, onBackground = White, onSurface = White)) {
        Scaffold(containerColor = Bg, bottomBar = {
            NavigationBar(containerColor = Panel, contentColor = White) {
                listOf("الرئيسية", "العادات", "أموالي", "أهدافي").forEachIndexed { index, label ->
                    val icons = listOf(Icons.Default.Dashboard, Icons.Default.CheckCircle, Icons.Default.AccountBalanceWallet, Icons.Default.Flag)
                    NavigationBarItem(selected = tab == index, onClick = { tab = index }, icon = { Icon(icons[index], null) }, label = { Text(label, fontSize = 11.sp) }, colors = NavigationBarItemDefaults.colors(selectedIconColor = Blue, selectedTextColor = Blue, indicatorColor = Blue.copy(alpha = .15f), unselectedIconColor = Muted, unselectedTextColor = Muted))
                }
            }
        }) { padding ->
            Box(Modifier.fillMaxSize().padding(padding)) {
                when (tab) {
                    0 -> Dashboard(entries, habits, goals, income, expense, doneCount, rateText, onAdd = { showEntry = true }, onHabits = { tab = 1 }, onAccounts = { showAccounts = true })
                    1 -> HabitsScreen(habits, onAdd = { showHabit = true }, onToggle = { i -> habits = habits.toMutableList().also { it[i] = it[i].copy(done = !it[i].done) }; saveHabits(prefs, habits) })
                    2 -> MoneyScreen(entries, onAdd = { showEntry = true }, onAccounts = { showAccounts = true })
                    else -> GoalsScreen(goals, onAdd = { showGoal = true })
                }
            }
        }
        if (showEntry) EntryDialog(onDismiss = { showEntry = false }, onSave = { item -> entries = entries + item; saveEntries(prefs, entries); showEntry = false })
        if (showHabit) SimpleTextDialog("إضافة عادة جديدة", "اسم العادة") { value -> habits = habits + Habit(value, false); saveHabits(prefs, habits); showHabit = false }
        if (showGoal) GoalDialog { goal -> goals = goals + goal; saveGoals(prefs, goals); showGoal = false }
        if (showAccounts) AccountsDialog(exchange, rateText, rateBusy, onClose = { showAccounts = false }, onManual = { exchange = it; prefs.edit().putFloat("exchange", it.toFloat()).apply(); rateText = "1 SAR ≈ ${"%.2f".format(it)} EGP" }, onFetch = {
            rateBusy = true
            // Network fetch is handled in a coroutine from the UI scope.
        })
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
fun Dashboard(entries: List<Entry>, habits: List<Habit>, goals: List<Goal>, income: Double, expense: Double, done: Int, rate: String, onAdd: () -> Unit, onHabits: () -> Unit, onAccounts: () -> Unit) {
    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 18.dp), contentPadding = PaddingValues(top = 22.dp, bottom = 22.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        item { ScreenTitle("مساء الخير 👋", "دي نظرة سريعة على تقدمك") }
        item {
            Card(colors = CardDefaults.cardColors(containerColor = Panel), shape = RoundedCornerShape(22.dp)) {
                Column(Modifier.fillMaxWidth().padding(18.dp), horizontalAlignment = Alignment.End) {
                    Text("ملخصك المالي", color = Muted, fontSize = 13.sp)
                    Spacer(Modifier.height(8.dp))
                    Text("${money(income - expense)}", color = White, fontSize = 30.sp, fontWeight = FontWeight.Bold)
                    Text("صافي الحركة المسجلة • حسب العملة الأصلية لكل عملية", color = Muted, fontSize = 10.sp)
                    Spacer(Modifier.height(16.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        MiniMetric("الدخل", money(income), Green, Modifier.weight(1f))
                        MiniMetric("المصروفات", money(expense), Color(0xFFFF718A), Modifier.weight(1f))
                    }
                }
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StatCard("إنجاز العادات", "$done / ${habits.size}", Icons.Default.CheckCircle, Modifier.weight(1f))
                StatCard("الأهداف", "${goals.size} أهداف", Icons.Default.Flag, Modifier.weight(1f))
            }
        }
        item {
            Card(colors = CardDefaults.cardColors(containerColor = Panel), shape = RoundedCornerShape(18.dp), modifier = Modifier.fillMaxWidth().clickable { onAccounts() }) {
                Row(Modifier.fillMaxWidth().padding(15.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.ChevronLeft, null, tint = Muted)
                    Spacer(Modifier.weight(1f))
                    Column(horizontalAlignment = Alignment.End) { Text("العملات والحسابات", color = White, fontWeight = FontWeight.SemiBold); Text(rate, color = Muted, fontSize = 12.sp) }
                    Spacer(Modifier.width(10.dp)); Icon(Icons.Default.CurrencyExchange, null, tint = Blue)
                }
            }
        }
        item { Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) { Text("إضافة حركة", color = Blue, modifier = Modifier.clickable { onAdd() }); Spacer(Modifier.weight(1f)); Text("نظرة عامة", color = White, fontWeight = FontWeight.Bold, fontSize = 18.sp) } }
        item { Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) { ActionTile("تسجيل دخل", Icons.Default.AddCircle, Modifier.weight(1f), onAdd); ActionTile("تسجيل مصروف", Icons.Default.RemoveCircle, Modifier.weight(1f), onAdd); ActionTile("العادات", Icons.Default.TaskAlt, Modifier.weight(1f), onHabits) } }
        item { Text("آخر الحركات", color = White, fontWeight = FontWeight.Bold, fontSize = 18.sp) }
        if (entries.isEmpty()) item { EmptyCard("لسه مفيش حركات مالية", "ابدأ بتسجيل أول دخل أو مصروف") }
        items(entries.takeLast(4).reversed()) { EntryRow(it) }
    }
}

@Composable fun MiniMetric(label: String, value: String, color: Color, modifier: Modifier) { Column(modifier.background(Bg, RoundedCornerShape(14.dp)).padding(12.dp), horizontalAlignment = Alignment.End) { Text(label, color = Muted, fontSize = 11.sp); Text(value, color = color, fontWeight = FontWeight.Bold, fontSize = 16.sp) } }
@Composable fun StatCard(label: String, value: String, icon: androidx.compose.ui.graphics.vector.ImageVector, modifier: Modifier) { Card(modifier, colors = CardDefaults.cardColors(containerColor = Panel), shape = RoundedCornerShape(18.dp)) { Column(Modifier.padding(15.dp).fillMaxWidth(), horizontalAlignment = Alignment.End) { Icon(icon, null, tint = Blue); Spacer(Modifier.height(12.dp)); Text(value, color = White, fontSize = 20.sp, fontWeight = FontWeight.Bold); Text(label, color = Muted, fontSize = 12.sp) } } }
@Composable fun ActionTile(label: String, icon: androidx.compose.ui.graphics.vector.ImageVector, modifier: Modifier, onClick: () -> Unit) { Card(modifier.clickable { onClick() }, colors = CardDefaults.cardColors(containerColor = Panel), shape = RoundedCornerShape(15.dp)) { Column(Modifier.fillMaxWidth().padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally) { Icon(icon, null, tint = Blue); Spacer(Modifier.height(6.dp)); Text(label, color = White, fontSize = 11.sp) } } }

@Composable fun HabitsScreen(habits: List<Habit>, onAdd: () -> Unit, onToggle: (Int) -> Unit) {
    Column(Modifier.fillMaxSize().padding(18.dp)) {
        ScreenTitle("عاداتي", "خطوة صغيرة كل يوم")
        Button(onClick = onAdd, modifier = Modifier.fillMaxWidth(), colors = ButtonDefaults.buttonColors(containerColor = Blue)) { Icon(Icons.Default.Add, null); Spacer(Modifier.width(8.dp)); Text("إضافة عادة") }
        Spacer(Modifier.height(14.dp))
        val done = habits.count { it.done }
        Card(colors = CardDefaults.cardColors(containerColor = Panel), shape = RoundedCornerShape(18.dp), modifier = Modifier.fillMaxWidth()) { Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) { Text("${if (habits.isEmpty()) 0 else done * 100 / habits.size}%", color = Blue, fontSize = 25.sp, fontWeight = FontWeight.Bold); Spacer(Modifier.weight(1f)); Column(horizontalAlignment = Alignment.End) { Text("إنجاز اليوم", color = White, fontWeight = FontWeight.Bold); Text("$done من ${habits.size} عادات", color = Muted, fontSize = 12.sp) } } }
        Spacer(Modifier.height(12.dp))
        LazyColumn(verticalArrangement = Arrangement.spacedBy(9.dp)) { items(habits.size) { i -> Card(colors = CardDefaults.cardColors(containerColor = Panel), shape = RoundedCornerShape(15.dp), modifier = Modifier.fillMaxWidth().clickable { onToggle(i) }) { Row(Modifier.padding(15.dp), verticalAlignment = Alignment.CenterVertically) { Checkbox(checked = habits[i].done, onCheckedChange = { onToggle(i) }, colors = CheckboxDefaults.colors(checkedColor = Green)); Spacer(Modifier.weight(1f)); Text(habits[i].title, color = White); Spacer(Modifier.width(10.dp)); Icon(Icons.Default.Repeat, null, tint = Blue) } } } }
        if (habits.isEmpty()) EmptyCard("ابدأ بعادة واحدة", "مثل القراءة أو المشي أو شرب المياه")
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
private fun loadHabits(p: android.content.SharedPreferences): List<Habit> = try { val a = JSONArray(p.getString("habits", "[]")); (0 until a.length()).map { val o = a.getJSONObject(it); Habit(o.getString("title"), o.getBoolean("done")) } } catch (_: Exception) { emptyList() }
private fun saveHabits(p: android.content.SharedPreferences, list: List<Habit>) { val a = JSONArray(); list.forEach { a.put(JSONObject().put("title", it.title).put("done", it.done)) }; p.edit().putString("habits", a.toString()).apply() }
private fun loadGoals(p: android.content.SharedPreferences): List<Goal> = try { val a = JSONArray(p.getString("goals", "[]")); (0 until a.length()).map { val o = a.getJSONObject(it); Goal(o.getString("title"), o.getDouble("current"), o.getDouble("target"), o.getString("currency")) } } catch (_: Exception) { emptyList() }
private fun saveGoals(p: android.content.SharedPreferences, list: List<Goal>) { val a = JSONArray(); list.forEach { a.put(JSONObject().put("title", it.title).put("current", it.current).put("target", it.target).put("currency", it.currency)) }; p.edit().putString("goals", a.toString()).apply() }
