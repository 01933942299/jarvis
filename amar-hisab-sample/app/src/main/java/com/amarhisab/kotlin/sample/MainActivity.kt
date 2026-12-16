package com.amarhisab.kotlin.sample

import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.PieChart
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.TrendingDown
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

// ---------- রঙ ----------
private val BgTop = Color(0xFF0A1B4D)
private val BgMid = Color(0xFF070B1E)
private val BgBottom = Color(0xFF1B0F38)
private val CardBg = Color(0x14FFFFFF)
private val CardBorder = Color(0x2EFFFFFF)
private val Accent = Color(0xFF2E7CF6)
private val TextMain = Color(0xFFF4F7FF)
private val TextSoft = Color(0xFFA9B7D9)
private val Green = Color(0xFF35D99A)
private val Red = Color(0xFFFF7A8A)

// ---------- ডেটা ----------
data class Tx(
    val id: Long,
    val isIncome: Boolean,
    val amount: Long,
    val category: String,
    val wallet: String,
    val note: String,
    val time: Long
)

data class Wallet(val name: String, val opening: Long, val color: Color)

private val Wallets = listOf(
    Wallet("নগদ", 5700, Color(0xFF5EA8FF)),
    Wallet("bKash", 6870, Color(0xFFF06292)),
    Wallet("ব্যাংক", 3430, Color(0xFF35D99A))
)

private const val MONTH_BUDGET = 15000L

private fun seedTxs(): List<Tx> {
    val now = System.currentTimeMillis()
    val h = 3600_000L
    val d = 24 * h
    return listOf(
        Tx(1, false, 450, "বাজার", "নগদ", "বাজার", now - 2 * h),
        Tx(2, false, 200, "মোবাইল রিচার্জ", "bKash", "মোবাইল রিচার্জ", now - 5 * h),
        Tx(3, false, 1200, "খাবার", "নগদ", "খাবার", now - d),
        Tx(4, false, 800, "যাতায়াত", "নগদ", "যাতায়াত", now - 2 * d),
        Tx(5, false, 770, "বিল", "bKash", "বিদ্যুৎ বিল", now - 3 * d),
        Tx(6, false, 6000, "বিল", "ব্যাংক", "বাসা ভাড়া", now - 4 * d),
        Tx(7, true, 3000, "অন্যান্য আয়", "bKash", "অন্যান্য আয়", now - 5 * d),
        Tx(8, true, 15000, "বেতন", "ব্যাংক", "বেতন", now - 6 * d)
    )
}

private fun loadTxs(context: Context): MutableList<Tx> {
    val prefs = context.getSharedPreferences("amar_hisab_sample", Context.MODE_PRIVATE)
    val raw = prefs.getString("txs", null)
    if (raw == null) {
        val seed = seedTxs()
        saveTxs(context, seed)
        return seed.toMutableList()
    }
    val list = mutableListOf<Tx>()
    val arr = JSONArray(raw)
    for (i in 0 until arr.length()) {
        val o = arr.getJSONObject(i)
        list.add(
            Tx(
                o.getLong("id"), o.getBoolean("inc"), o.getLong("amt"),
                o.getString("cat"), o.getString("wal"), o.optString("note"),
                o.getLong("time")
            )
        )
    }
    return list
}

private fun saveTxs(context: Context, txs: List<Tx>) {
    val arr = JSONArray()
    txs.forEach { t ->
        arr.put(
            JSONObject()
                .put("id", t.id).put("inc", t.isIncome).put("amt", t.amount)
                .put("cat", t.category).put("wal", t.wallet).put("note", t.note)
                .put("time", t.time)
        )
    }
    context.getSharedPreferences("amar_hisab_sample", Context.MODE_PRIVATE)
        .edit().putString("txs", arr.toString()).apply()
}

// ---------- বাংলা সংখ্যা ----------
private fun bnDigits(s: String): String {
    val bn = "০১২৩৪৫৬৭৮৯"
    return s.map { c -> if (c in '0'..'9') bn[c - '0'] else c }.joinToString("")
}

private fun money(amount: Long): String {
    val neg = amount < 0
    var digits = kotlin.math.abs(amount).toString()
    val parts = mutableListOf<String>()
    if (digits.length > 3) {
        parts.add(digits.takeLast(3))
        digits = digits.dropLast(3)
        while (digits.length > 2) {
            parts.add(0, digits.takeLast(2))
            digits = digits.dropLast(2)
        }
        if (digits.isNotEmpty()) parts.add(0, digits)
    } else {
        parts.add(digits)
    }
    return (if (neg) "- ৳ " else "৳ ") + bnDigits(parts.joinToString(","))
}

private fun dayLabel(time: Long): String {
    val cal = Calendar.getInstance()
    val today = cal.get(Calendar.DAY_OF_YEAR) to cal.get(Calendar.YEAR)
    cal.timeInMillis = time
    val that = cal.get(Calendar.DAY_OF_YEAR) to cal.get(Calendar.YEAR)
    return when {
        that == today -> "আজ"
        that.first == today.first - 1 && that.second == today.second -> "গতকাল"
        else -> bnDigits(SimpleDateFormat("d MMMM", Locale("bn", "BD")).format(time))
    }
}

private fun greeting(): String {
    return when (Calendar.getInstance().get(Calendar.HOUR_OF_DAY)) {
        in 5..11 -> "শুভ সকাল"
        in 12..14 -> "শুভ দুপুর"
        in 15..17 -> "শুভ বিকাল"
        in 18..20 -> "শুভ সন্ধ্যা"
        else -> "শুভ রাত"
    }
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(
                colorScheme = darkColorScheme(
                    primary = Accent, background = BgMid, surface = BgMid,
                    onBackground = TextMain, onSurface = TextMain
                )
            ) {
                App()
            }
        }
    }
}

private enum class Tab { HOME, HISAB, BUDGET, MORE }

@Composable
private fun App() {
    val context = LocalContext.current
    val txs = remember { mutableStateListOf<Tx>().apply { addAll(loadTxs(context)) } }
    var tab by remember { mutableStateOf(Tab.HOME) }
    var showAdd by remember { mutableStateOf(false) }

    fun persist() = saveTxs(context, txs)

    Box(
        Modifier.fillMaxSize().background(
            Brush.verticalGradient(listOf(BgTop, BgMid, BgBottom))
        )
    ) {
        Column(Modifier.fillMaxSize()) {
            Box(Modifier.weight(1f)) {
                when {
                    showAdd -> AddScreen(
                        onClose = { showAdd = false },
                        onSave = { tx ->
                            txs.add(0, tx); persist(); showAdd = false; tab = Tab.HOME
                        }
                    )
                    tab == Tab.HOME -> HomeScreen(txs)
                    tab == Tab.HISAB -> HisabScreen(txs) { tx ->
                        txs.remove(tx); persist()
                    }
                    tab == Tab.BUDGET -> BudgetScreen(txs)
                    tab == Tab.MORE -> MoreScreen(txs)
                }
            }
            if (!showAdd) BottomBar(tab, { tab = it }, { showAdd = true })
        }
    }
}

@Composable
private fun GlassCard(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Box(
        modifier.clip(RoundedCornerShape(24.dp)).background(CardBg)
            .border(1.dp, CardBorder, RoundedCornerShape(24.dp)).padding(18.dp)
    ) { content() }
}

@Composable
private fun BottomBar(tab: Tab, onTab: (Tab) -> Unit, onAdd: () -> Unit) {
    Box(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp)) {
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp))
                .background(Color(0xFF0D1430)).border(1.dp, CardBorder, RoundedCornerShape(28.dp))
                .padding(vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceAround,
            verticalAlignment = Alignment.CenterVertically
        ) {
            NavItem(Icons.Filled.Home, "হোম", tab == Tab.HOME) { onTab(Tab.HOME) }
            NavItem(Icons.Filled.ReceiptLong, "হিসাব", tab == Tab.HISAB) { onTab(Tab.HISAB) }
            Spacer(Modifier.width(56.dp))
            NavItem(Icons.Filled.PieChart, "বাজেট", tab == Tab.BUDGET) { onTab(Tab.BUDGET) }
            NavItem(Icons.Filled.MoreHoriz, "আরও", tab == Tab.MORE) { onTab(Tab.MORE) }
        }
        Box(
            Modifier.align(Alignment.TopCenter).padding(top = 2.dp).size(56.dp)
                .clip(CircleShape).background(Accent).clickable { onAdd() },
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Filled.Add, "খরচ বা আয় যোগ করো", tint = Color.White, modifier = Modifier.size(30.dp))
        }
    }
}

@Composable
private fun NavItem(icon: ImageVector, label: String, selected: Boolean, onClick: () -> Unit) {
    Column(
        Modifier.clip(RoundedCornerShape(16.dp)).clickable { onClick() }.padding(horizontal = 10.dp, vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(icon, label, tint = if (selected) Accent else TextSoft, modifier = Modifier.size(24.dp))
        Text(label, color = if (selected) Accent else TextSoft, fontSize = 12.sp)
    }
}

// ---------- হোম ----------
@Composable
private fun HomeScreen(txs: List<Tx>) {
    val income = txs.filter { it.isIncome }.sumOf { it.amount }
    val expense = txs.filter { !it.isIncome }.sumOf { it.amount }
    val balance = Wallets.sumOf { it.opening } + income - expense
    val dateText = bnDigits(
        SimpleDateFormat("EEEE, d MMMM yyyy", Locale("bn", "BD"))
            .format(System.currentTimeMillis())
    )
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(18.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("আমার হিসাব", color = TextMain, fontSize = 30.sp, fontWeight = FontWeight.Bold)
                    Text("Kotlin নমুনা সংস্করণ", color = Accent, fontSize = 14.sp)
                }
                Box(
                    Modifier.size(46.dp).clip(CircleShape).background(Accent),
                    contentAlignment = Alignment.Center
                ) { Text("জু", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold) }
            }
            Spacer(Modifier.height(14.dp))
            Text("${greeting()}, জুয়েল", color = TextMain, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
            Text(dateText, color = TextSoft, fontSize = 14.sp)
        }
        item {
            GlassCard(Modifier.fillMaxWidth()) {
                Column {
                    Text("মোট ব্যালেন্স", color = TextSoft, fontSize = 15.sp)
                    Text(money(balance), color = TextMain, fontSize = 42.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Pill("এই মাসে আয় ${money(income)}", Green)
                        Pill("খরচ ${money(expense)}", Red)
                    }
                }
            }
        }
        item { Text("আমার ওয়ালেট", color = TextMain, fontSize = 20.sp, fontWeight = FontWeight.SemiBold) }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Wallets.forEach { w ->
                    val bal = w.opening + txs.filter { it.wallet == w.name }
                        .sumOf { if (it.isIncome) it.amount else -it.amount }
                    GlassCard(Modifier.weight(1f)) {
                        Column {
                            Box(Modifier.size(26.dp).clip(CircleShape).background(w.color))
                            Spacer(Modifier.height(10.dp))
                            Text(w.name, color = TextSoft, fontSize = 14.sp)
                            Text(money(bal), color = TextMain, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
        item { BudgetCard(expense) }
        item { Text("সাম্প্রতিক হিসাব", color = TextMain, fontSize = 20.sp, fontWeight = FontWeight.SemiBold) }
        items(txs.sortedByDescending { it.time }.take(5)) { tx -> TxRow(tx, null) }
    }
}

@Composable
private fun Pill(text: String, color: Color) {
    Box(
        Modifier.clip(RoundedCornerShape(50.dp)).background(color.copy(alpha = 0.18f))
            .padding(horizontal = 12.dp, vertical = 6.dp)
    ) { Text(text, color = color, fontSize = 13.sp, fontWeight = FontWeight.SemiBold) }
}

@Composable
private fun BudgetCard(expense: Long) {
    val pct = if (MONTH_BUDGET > 0) (expense * 100 / MONTH_BUDGET).toInt() else 0
    val monthName = SimpleDateFormat("MMMM", Locale("bn", "BD")).format(System.currentTimeMillis())
    GlassCard(Modifier.fillMaxWidth()) {
        Column {
            Row {
                Text("$monthName মাসের বাজেট", color = TextMain, fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                Text(bnDigits("$pct%"), color = Accent, fontSize = 17.sp, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.height(12.dp))
            Box(
                Modifier.fillMaxWidth().height(12.dp).clip(RoundedCornerShape(50.dp))
                    .background(Color.White.copy(alpha = 0.85f))
            ) {
                Box(
                    Modifier.fillMaxWidth((pct.coerceIn(0, 100)) / 100f).height(12.dp)
                        .clip(RoundedCornerShape(50.dp)).background(Accent)
                )
            }
            Spacer(Modifier.height(10.dp))
            Text(
                "${money(expense)} খরচ · বাকি ${money(MONTH_BUDGET - expense)}",
                color = TextSoft, fontSize = 14.sp
            )
        }
    }
}

@Composable
private fun TxRow(tx: Tx, onDelete: (() -> Unit)?) {
    GlassCard(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(42.dp).clip(CircleShape)
                    .background((if (tx.isIncome) Green else Accent).copy(alpha = 0.25f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    if (tx.isIncome) Icons.Filled.TrendingUp else Icons.Filled.TrendingDown,
                    tx.category, tint = if (tx.isIncome) Green else Accent,
                    modifier = Modifier.size(22.dp)
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(tx.note.ifBlank { tx.category }, color = TextMain, fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold)
                Text("${dayLabel(tx.time)} · ${tx.wallet} · ${tx.category}",
                    color = TextSoft, fontSize = 13.sp)
            }
            Text(
                (if (tx.isIncome) "+ " else "- ") + money(tx.amount),
                color = if (tx.isIncome) Green else Red,
                fontSize = 17.sp, fontWeight = FontWeight.Bold
            )
            if (onDelete != null) {
                IconButton(onClick = onDelete) {
                    Icon(Icons.Filled.Delete, "মুছে ফেলো", tint = TextSoft, modifier = Modifier.size(20.dp))
                }
            }
        }
    }
}

// ---------- হিসাব তালিকা ----------
@Composable
private fun HisabScreen(txs: List<Tx>, onDelete: (Tx) -> Unit) {
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text("সব হিসাব", color = TextMain, fontSize = 28.sp, fontWeight = FontWeight.Bold)
            Text("নিচের + বাটনে নতুন খরচ বা আয় যোগ করো", color = TextSoft, fontSize = 14.sp)
            Spacer(Modifier.height(6.dp))
        }
        if (txs.isEmpty()) {
            item { Text("এখনো কোনো হিসাব নেই", color = TextSoft, fontSize = 16.sp) }
        }
        items(txs.sortedByDescending { it.time }) { tx -> TxRow(tx) { onDelete(tx) } }
    }
}

// ---------- বাজেট ----------
@Composable
private fun BudgetScreen(txs: List<Tx>) {
    val expense = txs.filter { !it.isIncome }.sumOf { it.amount }
    val byCategory = txs.filter { !it.isIncome }
        .groupBy { it.category }
        .mapValues { e -> e.value.sumOf { it.amount } }
        .entries.sortedByDescending { it.value }
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text("বাজেট", color = TextMain, fontSize = 28.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(8.dp))
            BudgetCard(expense)
            Spacer(Modifier.height(8.dp))
            Text("ক্যাটাগরি অনুযায়ী খরচ", color = TextMain, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
        }
        items(byCategory) { (cat, amt) ->
            GlassCard(Modifier.fillMaxWidth()) {
                Column {
                    Row {
                        Text(cat, color = TextMain, fontSize = 16.sp, modifier = Modifier.weight(1f))
                        Text(money(amt), color = Red, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    }
                    Spacer(Modifier.height(8.dp))
                    Box(
                        Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(50.dp))
                            .background(Color.White.copy(alpha = 0.2f))
                    ) {
                        val frac = if (expense > 0) amt.toFloat() / expense else 0f
                        Box(
                            Modifier.fillMaxWidth(frac).height(8.dp)
                                .clip(RoundedCornerShape(50.dp)).background(Accent)
                        )
                    }
                }
            }
        }
    }
}

// ---------- আরও / ওয়ালেট ----------
@Composable
private fun MoreScreen(txs: List<Tx>) {
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text("ওয়ালেট", color = TextMain, fontSize = 28.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(6.dp))
        }
        items(Wallets) { w ->
            val bal = w.opening + txs.filter { it.wallet == w.name }
                .sumOf { if (it.isIncome) it.amount else -it.amount }
            GlassCard(Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier.size(46.dp).clip(CircleShape).background(w.color.copy(alpha = 0.3f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Filled.AccountBalanceWallet, w.name, tint = w.color,
                            modifier = Modifier.size(24.dp))
                    }
                    Spacer(Modifier.width(14.dp))
                    Text(w.name, color = TextMain, fontSize = 18.sp,
                        fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                    Text(money(bal), color = TextMain, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
        item {
            Spacer(Modifier.height(10.dp))
            GlassCard(Modifier.fillMaxWidth()) {
                Column {
                    Text("এটা নমুনা সংস্করণ", color = TextMain, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "এই নমুনায় নমুনা হিসাব দেওয়া আছে। এখানে যা যোগ করবে তা শুধু এই নমুনা অ্যাপেই থাকবে — তোমার আসল আমার হিসাব অ্যাপের ডেটায় কোনো হাত পড়বে না। পছন্দ হলে সব ফিচারসহ পুরো Kotlin সংস্করণ বানানো হবে।",
                        color = TextSoft, fontSize = 14.sp
                    )
                }
            }
        }
    }
}

// ---------- খরচ/আয় যোগ ----------
@Composable
private fun AddScreen(onClose: () -> Unit, onSave: (Tx) -> Unit) {
    var isIncome by remember { mutableStateOf(false) }
    var amountText by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    var wallet by remember { mutableStateOf(Wallets[0].name) }
    val expenseCats = listOf("বাজার", "খাবার", "যাতায়াত", "বিল", "মোবাইল রিচার্জ", "শিক্ষা", "চিকিৎসা", "অন্যান্য")
    val incomeCats = listOf("বেতন", "ব্যবসা", "অন্যান্য আয়")
    var category by remember { mutableStateOf(expenseCats[0]) }
    val amount = amountText.toLongOrNull() ?: 0L

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(18.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("নতুন হিসাব", color = TextMain, fontSize = 28.sp,
                    fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                IconButton(onClick = onClose) {
                    Icon(Icons.Filled.Close, "বন্ধ করো", tint = TextMain)
                }
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                ChoiceChip("খরচ", !isIncome, Modifier.weight(1f)) {
                    isIncome = false; category = expenseCats[0]
                }
                ChoiceChip("আয়", isIncome, Modifier.weight(1f)) {
                    isIncome = true; category = incomeCats[0]
                }
            }
        }
        item {
            OutlinedTextField(
                value = amountText,
                onValueChange = { v -> amountText = v.filter { it.isDigit() }.take(9) },
                label = { Text("পরিমাণ (টাকা)") },
                placeholder = { Text("যেমন ৫০০") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                colors = fieldColors()
            )
        }
        item { Text("ক্যাটাগরি", color = TextMain, fontSize = 17.sp, fontWeight = FontWeight.SemiBold) }
        item {
            ChipGrid(if (isIncome) incomeCats else expenseCats, category) { category = it }
        }
        item { Text("ওয়ালেট", color = TextMain, fontSize = 17.sp, fontWeight = FontWeight.SemiBold) }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Wallets.forEach { w ->
                    ChoiceChip(w.name, wallet == w.name, Modifier.weight(1f)) { wallet = w.name }
                }
            }
        }
        item {
            OutlinedTextField(
                value = note,
                onValueChange = { note = it },
                label = { Text("নোট (ইচ্ছা হলে)") },
                placeholder = { Text("যেমন আজকের বাজার") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                colors = fieldColors()
            )
        }
        item {
            Button(
                onClick = {
                    onSave(
                        Tx(
                            System.currentTimeMillis(), isIncome, amount, category,
                            wallet, note.trim(), System.currentTimeMillis()
                        )
                    )
                },
                enabled = amount > 0,
                modifier = Modifier.fillMaxWidth().height(56.dp),
                shape = RoundedCornerShape(18.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Accent)
            ) {
                Text(
                    if (amount > 0) "সেভ করো · ${money(amount)}" else "পরিমাণ লেখো",
                    fontSize = 17.sp, fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@Composable
private fun fieldColors() = OutlinedTextFieldDefaults.colors(
    focusedTextColor = TextMain, unfocusedTextColor = TextMain,
    focusedBorderColor = Accent, unfocusedBorderColor = CardBorder,
    focusedLabelColor = Accent, unfocusedLabelColor = TextSoft,
    cursorColor = Accent,
    focusedPlaceholderColor = TextSoft, unfocusedPlaceholderColor = TextSoft
)

@Composable
private fun ChoiceChip(label: String, selected: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Surface(
        modifier = modifier.clip(RoundedCornerShape(16.dp)).clickable { onClick() },
        shape = RoundedCornerShape(16.dp),
        color = if (selected) Accent else CardBg
    ) {
        Box(Modifier.padding(vertical = 14.dp), contentAlignment = Alignment.Center) {
            Text(label, color = if (selected) Color.White else TextSoft,
                fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun ChipGrid(options: List<String>, selected: String, onSelect: (String) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        options.chunked(3).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                row.forEach { opt ->
                    ChoiceChip(opt, selected == opt, Modifier.weight(1f)) { onSelect(opt) }
                }
                repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}
