package com.wallet.expensetracker

import android.app.DatePickerDialog
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.wallet.expensetracker.data.CategoryBudget
import com.wallet.expensetracker.data.WalletTransaction
import com.wallet.expensetracker.ui.WalletViewModel
import com.wallet.expensetracker.ui.formatRupees
import com.wallet.expensetracker.ui.toPaiseOrNull
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { WalletApp() }
    }
}

private val WalletBlue = Color(0xFF4778D5)
private val WalletMint = Color(0xFF75CDB5)
private val WalletCoral = Color(0xFFE58C83)
private val Categories = listOf("Food", "Travel", "Shopping", "Bills", "Entertainment", "Health", "Education", "Salary", "Other")

@Composable
fun WalletApp(vm: WalletViewModel = viewModel()) {
    val context = LocalContext.current
    val preferences = remember { context.getSharedPreferences("wallet_preferences", 0) }
    var dark by remember { mutableStateOf(preferences.getBoolean("dark_theme", false)) }
    val colors = if (dark) darkColorScheme(
        primary = Color(0xFF9DBBFF), secondary = Color(0xFF8EDBC8),
        background = Color(0xFF10141C), surface = Color(0xFF191F2A),
        surfaceVariant = Color(0xFF252D3A)
    ) else lightColorScheme(
        primary = WalletBlue, secondary = Color(0xFF268B78),
        background = Color(0xFFF3F6FB), surface = Color(0xFFFFFFFF),
        surfaceVariant = Color(0xFFE9EEF6)
    )
    val transactions by vm.transactions.collectAsState()
    val budgets by vm.budgets.collectAsState()
    var tab by remember { mutableStateOf("Home") }
    var showAdd by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<WalletTransaction?>(null) }
    var showSettings by remember { mutableStateOf(false) }
    var showProfile by remember { mutableStateOf(false) }
    var typeFilter by remember { mutableStateOf("All") }
    var periodFilter by remember { mutableStateOf("This month") }
    var categoryFilter by remember { mutableStateOf("All") }
    var activityDate by remember { mutableStateOf<Long?>(null) }
    var pendingBackup by remember { mutableStateOf("") }

    val backupLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri: Uri? ->
        if (uri != null) {
            runCatching { context.contentResolver.openOutputStream(uri)?.bufferedWriter()?.use { it.write(pendingBackup) } }
                .onSuccess { Toast.makeText(context, "Backup saved", Toast.LENGTH_SHORT).show() }
                .onFailure { Toast.makeText(context, "Could not save backup", Toast.LENGTH_LONG).show() }
        }
    }
    val csvLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri: Uri? ->
        if (uri != null) {
            val csv = transactionsToCsv(transactions)
            runCatching { context.contentResolver.openOutputStream(uri)?.bufferedWriter()?.use { it.write(csv) } }
                .onSuccess { Toast.makeText(context, "CSV exported", Toast.LENGTH_SHORT).show() }
                .onFailure { Toast.makeText(context, "Could not export CSV", Toast.LENGTH_LONG).show() }
        }
    }
    val restoreLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) {
            val result = runCatching {
                context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                    ?: error("Unable to read selected file")
            }.mapCatching(::parseBackup)
            result.onSuccess { (items, limits) ->
                vm.restore(items, limits) { ok, error ->
                    Toast.makeText(context, if (ok) "Backup restored" else (error ?: "Restore failed"), Toast.LENGTH_LONG).show()
                }
            }.onFailure { Toast.makeText(context, "Invalid backup: ${it.message}", Toast.LENGTH_LONG).show() }
        }
    }

    val totalExpense = transactions.filter { it.type == "Expense" }.sumOf { it.amountPaise }
    val totalIncome = transactions.filter { it.type == "Income" }.sumOf { it.amountPaise }
    val currentMonthExpenses = transactions.filter { it.type == "Expense" && inMonth(it.dateMillis, 0) }.sumOf { it.amountPaise }

    MaterialTheme(colorScheme = colors) {
        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            bottomBar = {
                NavigationBar(
                    containerColor = MaterialTheme.colorScheme.surface.copy(alpha = .97f),
                    tonalElevation = 0.dp
                ) {
                    listOf(
                        Triple("Home", Icons.Rounded.Home, "Home"),
                        Triple("Activity", Icons.Rounded.ReceiptLong, "Activity"),
                        Triple("Add", Icons.Rounded.AddCircle, "Add"),
                        Triple("Budget", Icons.Rounded.PieChart, "Budget"),
                        Triple("Insights", Icons.Rounded.Insights, "Insights")
                    ).forEach { (name, icon, _) ->
                        NavigationBarItem(
                            selected = tab == name,
                            onClick = { if (name == "Add") { editing = null; showAdd = true } else { tab = name; showSettings = false; showProfile = false } },
                            icon = { Icon(icon, contentDescription = name) },
                            label = { Text(name) }
                        )
                    }
                }
            }
        ) { padding ->
            Column(Modifier.fillMaxSize().padding(padding).padding(horizontal = 18.dp)) {
                Row(
                    Modifier.fillMaxWidth().padding(top = 15.dp, bottom = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text("W A L L E T", color = WalletBlue, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                        Text(
                            when { showSettings -> "Settings"; showProfile -> "Profile"; else -> tab },
                            style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold
                        )
                    }
                    Row {
                        IconButton(onClick = { showProfile = !showProfile; showSettings = false }) { Icon(Icons.Rounded.AccountCircle, "Profile") }
                        IconButton(onClick = { showSettings = !showSettings; showProfile = false }) { Icon(Icons.Rounded.Settings, "Settings") }
                    }
                }

                when {
                    showSettings -> SettingsScreen(
                        dark = dark,
                        onDarkChange = { dark = it; preferences.edit().putBoolean("dark_theme", it).apply() },
                        onBackup = {
                            pendingBackup = createBackup(transactions, budgets)
                            backupLauncher.launch("wallet-backup.json")
                        },
                        onRestore = { restoreLauncher.launch(arrayOf("application/json", "text/json", "*/*")) },
                        onCsv = { csvLauncher.launch("wallet-transactions.csv") }
                    )
                    showProfile -> ProfileScreen(transactions.size, totalIncome, totalExpense)
                    tab == "Home" -> {
                        BalanceCard(totalIncome - totalExpense)
                        Row(Modifier.fillMaxWidth().padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            MetricCard("Income", totalIncome, Modifier.weight(1f), WalletMint)
                            MetricCard("Expenses", totalExpense, Modifier.weight(1f), WalletCoral)
                        }
                        Row(Modifier.fillMaxWidth().padding(top = 18.dp, bottom = 8.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            SectionTitle("Recent activity")
                            TextButton(onClick = { tab = "Activity"; showProfile = false; showSettings = false }) { Text("See all") }
                        }
                        TransactionList(transactions.take(8), onEdit = { editing = it; showAdd = true }, onDelete = vm::delete, modifier = Modifier.weight(1f))
                    }
                    tab == "Activity" -> {
                        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf("All", "Expense", "Income").forEach { item ->
                                FilterChip(selected = typeFilter == item, onClick = { typeFilter = item }, label = { Text(item) })
                            }
                        }
                        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf("All time", "This month", "Last month").forEach { item ->
                                FilterChip(selected = periodFilter == item, onClick = { periodFilter = item }, label = { Text(item) })
                            }
                        }
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = {
                                val cal = Calendar.getInstance()
                                DatePickerDialog(context, { _, year, month, day ->
                                    activityDate = Calendar.getInstance().apply { set(year, month, day, 0, 0, 0); set(Calendar.MILLISECOND, 0) }.timeInMillis
                                }, cal.get(Calendar.YEAR), cal.get(Calendar.MONTH), cal.get(Calendar.DAY_OF_MONTH)).show()
                            }) { Icon(Icons.Rounded.CalendarMonth, null); Spacer(Modifier.width(6.dp)); Text(activityDate?.let { SimpleDateFormat("dd MMM yyyy", Locale.getDefault()).format(Date(it)) } ?: "Choose date") }
                            if (activityDate != null) TextButton(onClick = { activityDate = null }) { Text("Clear") }
                        }
                        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            (listOf("All") + transactions.map { it.category }.distinct().sorted()).forEach { item ->
                                FilterChip(selected = categoryFilter == item, onClick = { categoryFilter = item }, label = { Text(item) })
                            }
                        }
                        val filtered = transactions.filter { item ->
                            (typeFilter == "All" || item.type == typeFilter) &&
                                (activityDate?.let { sameCalendarDay(item.dateMillis, it) } ?: matchesPeriod(item.dateMillis, periodFilter)) &&
                                (categoryFilter == "All" || item.category == categoryFilter)
                        }
                        Text("${filtered.size} transactions", color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(vertical = 8.dp))
                        TransactionList(filtered, onEdit = { editing = it; showAdd = true }, onDelete = vm::delete, modifier = Modifier.weight(1f))
                    }
                    tab == "Budget" -> {
                        BudgetScreen(
                            budgets = budgets,
                            transactions = transactions,
                            onSave = vm::budget,
                            onRemove = vm::removeBudget
                        )
                    }
                    else -> InsightsScreen(transactions)
                }
            }
            if (showAdd) {
                TransactionDialog(
                    initial = editing,
                    onDismiss = { showAdd = false; editing = null },
                    onSave = { original, title, amount, category, type, method, note ->
                        if (original == null) vm.add(title, amount, category, type, method, note)
                        else vm.update(original, title, amount, category, type, method, note)
                        showAdd = false
                        editing = null
                    }
                )
            }
        }
    }
}

@Composable
private fun BalanceCard(balance: Long) {
    Card(shape = RoundedCornerShape(28.dp), modifier = Modifier.fillMaxWidth().height(164.dp)) {
        Box(Modifier.fillMaxSize().background(Brush.linearGradient(listOf(Color(0xFF20365D), Color(0xFF527ED0)))).padding(22.dp)) {
            Column {
                Text("TOTAL BALANCE", color = Color.White.copy(alpha = .75f), letterSpacing = 1.5.sp)
                Text(formatRupees(balance), color = Color.White, style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(12.dp))
                Text("Your money, clearly.", color = Color.White.copy(alpha = .82f))
            }
        }
    }
}

@Composable
private fun MetricCard(label: String, amount: Long, modifier: Modifier, tint: Color) {
    Card(modifier, shape = RoundedCornerShape(22.dp)) {
        Column(Modifier.padding(15.dp)) {
            Box(Modifier.size(9.dp).clip(CircleShape).background(tint))
            Text(label, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 8.dp))
            Text(formatRupees(amount), fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(text, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
}

@Composable
private fun TransactionList(
    rows: List<WalletTransaction>,
    onEdit: (WalletTransaction) -> Unit,
    onDelete: (WalletTransaction) -> Unit,
    modifier: Modifier = Modifier
) {
    if (rows.isEmpty()) {
        Box(modifier.fillMaxWidth().padding(28.dp), contentAlignment = Alignment.Center) {
            Text("Nothing here yet. Tap Add to record a transaction.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    } else {
        LazyColumn(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(rows, key = { it.id }) { item ->
                var confirmDelete by remember(item.id) { mutableStateOf(false) }
                Card(shape = RoundedCornerShape(19.dp), modifier = Modifier.fillMaxWidth().clickable { onEdit(item) }) {
                    Row(Modifier.padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(40.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary.copy(alpha = .12f)), contentAlignment = Alignment.Center) {
                            Icon(if (item.type == "Income") Icons.Rounded.ArrowDownward else Icons.Rounded.ArrowUpward, null, tint = MaterialTheme.colorScheme.primary)
                        }
                        Column(Modifier.weight(1f).padding(start = 11.dp)) {
                            Text(item.title, fontWeight = FontWeight.SemiBold)
                            Text("${item.category} · ${item.paymentMethod} · ${SimpleDateFormat("dd MMM", Locale.getDefault()).format(Date(item.dateMillis))}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text((if (item.type == "Income") "+" else "−") + formatRupees(item.amountPaise), fontWeight = FontWeight.Bold)
                            Row {
                                IconButton(onClick = { onEdit(item) }, modifier = Modifier.size(30.dp)) { Icon(Icons.Rounded.Edit, "Edit", modifier = Modifier.size(16.dp)) }
                                IconButton(onClick = { confirmDelete = true }, modifier = Modifier.size(30.dp)) { Icon(Icons.Rounded.DeleteOutline, "Delete", modifier = Modifier.size(16.dp)) }
                            }
                        }
                    }
                }
                if (confirmDelete) {
                    AlertDialog(
                        onDismissRequest = { confirmDelete = false },
                        title = { Text("Delete transaction?") },
                        text = { Text("This will permanently remove ${item.title} from this device.") },
                        confirmButton = {
                            TextButton(onClick = { onDelete(item); confirmDelete = false }) { Text("Delete", color = MaterialTheme.colorScheme.error) }
                        },
                        dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } }
                    )
                }
            }
        }
    }
}

@Composable
private fun TransactionDialog(
    initial: WalletTransaction?,
    onDismiss: () -> Unit,
    onSave: (WalletTransaction?, String, String, String, String, String, String) -> Unit
) {
    var title by remember(initial?.id) { mutableStateOf(initial?.title ?: "") }
    var amount by remember(initial?.id) { mutableStateOf(initial?.amountPaise?.let { String.format(Locale.US, "%.2f", it / 100.0) } ?: "") }
    var category by remember(initial?.id) { mutableStateOf(initial?.category ?: "Food") }
    var type by remember(initial?.id) { mutableStateOf(initial?.type ?: "Expense") }
    var method by remember(initial?.id) { mutableStateOf(initial?.paymentMethod ?: "UPI") }
    var note by remember(initial?.id) { mutableStateOf(initial?.note ?: "") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "New transaction" else "Edit transaction") },
        text = {
            Column(Modifier.heightIn(max = 460.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(title, { title = it }, label = { Text("Title") }, singleLine = true)
                OutlinedTextField(amount, { amount = it }, label = { Text("Amount (₹)") }, singleLine = true)
                Text("Category", style = MaterialTheme.typography.labelMedium)
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Categories.forEach { cat -> FilterChip(selected = category == cat, onClick = { category = cat }, label = { Text(cat) }) }
                }
                OutlinedTextField(category, { category = it }, label = { Text("Or enter a category") }, singleLine = true)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = type == "Expense", onClick = { type = "Expense" }, label = { Text("Expense") })
                    FilterChip(selected = type == "Income", onClick = { type = "Income" }, label = { Text("Income") })
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = method == "UPI", onClick = { method = "UPI" }, label = { Text("UPI") })
                    FilterChip(selected = method == "Cash", onClick = { method = "Cash" }, label = { Text("Cash") })
                }
                OutlinedTextField(note, { note = it }, label = { Text("Note (optional)") }, singleLine = true)
            }
        },
        confirmButton = {
            Button(onClick = { onSave(initial, title, amount, category, type, method, note) }, enabled = title.isNotBlank() && amount.toPaiseOrNull() != null && category.isNotBlank()) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
private fun BudgetScreen(
    budgets: List<CategoryBudget>,
    transactions: List<WalletTransaction>,
    onSave: (String, String) -> Unit,
    onRemove: (String) -> Unit
) {
    var category by remember { mutableStateOf("Food") }
    var amount by remember { mutableStateOf("") }
    Column(Modifier.fillMaxSize()) {
        Card(shape = RoundedCornerShape(24.dp), modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                Text("Monthly category limit", fontWeight = FontWeight.Bold)
                OutlinedTextField(category, { category = it }, label = { Text("Category") }, singleLine = true)
                OutlinedTextField(amount, { amount = it }, label = { Text("Limit (₹)") }, singleLine = true)
                Button(onClick = { onSave(category, amount); amount = "" }, enabled = category.isNotBlank() && amount.toPaiseOrNull() != null, modifier = Modifier.fillMaxWidth()) { Text("Save budget") }
            }
        }
        Text("This month's progress", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, modifier = Modifier.padding(vertical = 14.dp))
        if (budgets.isEmpty()) Text("Create a category budget to track your spending.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        LazyColumn(verticalArrangement = Arrangement.spacedBy(9.dp)) {
            items(budgets, key = { it.category }) { budget ->
                val spent = transactions.filter { it.type == "Expense" && it.category.equals(budget.category, true) && inMonth(it.dateMillis, 0) }.sumOf { it.amountPaise }
                val ratio = (spent.toFloat() / budget.limitPaise.toFloat()).coerceIn(0f, 1f)
                Card(shape = RoundedCornerShape(20.dp), modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(15.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(budget.category, Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
                            Text("${formatRupees(spent)} / ${formatRupees(budget.limitPaise)}", style = MaterialTheme.typography.bodySmall)
                        }
                        LinearProgressIndicator(progress = { ratio }, modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp))
                        val status = when { spent >= budget.limitPaise -> "Limit reached — spending alert"; spent >= budget.limitPaise * 8 / 10 -> "You have used 80% of this budget"; else -> "On track" }
                        Text(status, color = if (spent >= budget.limitPaise) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                        TextButton(onClick = { onRemove(budget.category) }) { Text("Remove budget") }
                    }
                }
            }
        }
    }
}

@Composable
private fun InsightsScreen(transactions: List<WalletTransaction>) {
    val monthIncome = transactions.filter { it.type == "Income" && inMonth(it.dateMillis, 0) }.sumOf { it.amountPaise }
    val monthExpense = transactions.filter { it.type == "Expense" && inMonth(it.dateMillis, 0) }.sumOf { it.amountPaise }
    val months = remember(transactions) {
        (5 downTo 0).map { monthOffset ->
            val cal = Calendar.getInstance().apply {
                add(Calendar.MONTH, -monthOffset)
                set(Calendar.DAY_OF_MONTH, 1); set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
            }
            val start = cal.timeInMillis
            cal.add(Calendar.MONTH, 1)
            val end = cal.timeInMillis - 1
            val rows = transactions.filter { it.dateMillis in start..end }
            val income = rows.filter { it.type == "Income" }.sumOf { it.amountPaise }
            val expense = rows.filter { it.type == "Expense" }.sumOf { it.amountPaise }
            Triple(SimpleDateFormat("MMM", Locale.getDefault()).format(Date(start)), income, expense)
        }
    }
    val categoryTotals = transactions.filter { it.type == "Expense" && inMonth(it.dateMillis, 0) }
        .groupBy { it.category }.mapValues { it.value.sumOf { t -> t.amountPaise } }
        .toList().sortedByDescending { it.second }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            MetricCard("Month income", monthIncome, Modifier.weight(1f), WalletMint)
            MetricCard("Month expenses", monthExpense, Modifier.weight(1f), WalletCoral)
        }
        Card(shape = RoundedCornerShape(24.dp), modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(17.dp)) {
                Text("Monthly cash flow", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Text("Income and expenses · last 6 months", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                Canvas(Modifier.fillMaxWidth().height(150.dp).padding(top = 12.dp)) {
                    val maxValue = (months.maxOfOrNull { maxOf(it.second, it.third) } ?: 0L).coerceAtLeast(1L).toFloat()
                    val slot = size.width / months.size
                    val barWidth = slot * .22f
                    months.forEachIndexed { index, month ->
                        val incomeHeight = (month.second / maxValue) * (size.height - 8f)
                        val expenseHeight = (month.third / maxValue) * (size.height - 8f)
                        val groupStart = index * slot + slot / 2f
                        drawRoundRect(
                            color = WalletMint,
                            topLeft = Offset(groupStart - barWidth - 2f, size.height - incomeHeight),
                            size = Size(barWidth, incomeHeight.coerceAtLeast(3f)),
                            cornerRadius = CornerRadius(8f, 8f)
                        )
                        drawRoundRect(
                            color = WalletBlue,
                            topLeft = Offset(groupStart + 2f, size.height - expenseHeight),
                            size = Size(barWidth, expenseHeight.coerceAtLeast(3f)),
                            cornerRadius = CornerRadius(8f, 8f)
                        )
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    months.forEach { Text(it.first, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp), modifier = Modifier.padding(top = 10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) { Box(Modifier.size(8.dp).clip(CircleShape).background(WalletMint)); Text(" Income", style = MaterialTheme.typography.labelSmall) }
                    Row(verticalAlignment = Alignment.CenterVertically) { Box(Modifier.size(8.dp).clip(CircleShape).background(WalletBlue)); Text(" Expenses", style = MaterialTheme.typography.labelSmall) }
                }
                Text("Monthly net: ${formatRupees(monthIncome - monthExpense)}", fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 12.dp))
            }
        }
        Card(shape = RoundedCornerShape(24.dp), modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(17.dp)) {
                Text("This month's categories", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                if (categoryTotals.isEmpty()) Text("No expenses recorded this month.", modifier = Modifier.padding(top = 10.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
                categoryTotals.forEach { (name, value) ->
                    val max = (categoryTotals.maxOfOrNull { it.second } ?: 1L).coerceAtLeast(1L)
                    Row(Modifier.fillMaxWidth().padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(name, Modifier.width(105.dp), style = MaterialTheme.typography.bodyMedium)
                        LinearProgressIndicator(progress = { value.toFloat() / max }, modifier = Modifier.weight(1f).height(8.dp))
                        Text(formatRupees(value), Modifier.padding(start = 8.dp), style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsScreen(
    dark: Boolean,
    onDarkChange: (Boolean) -> Unit,
    onBackup: () -> Unit,
    onRestore: () -> Unit,
    onCsv: () -> Unit
) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Card(shape = RoundedCornerShape(22.dp), modifier = Modifier.fillMaxWidth()) {
            Row(Modifier.padding(17.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Dark appearance", fontWeight = FontWeight.SemiBold)
                    Text("Choose a comfortable theme", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Switch(checked = dark, onCheckedChange = onDarkChange)
            }
        }
        Card(shape = RoundedCornerShape(22.dp), modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(17.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Your data", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Text("Wallet stores transactions locally on this device. Back up your data before moving to another phone.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                OutlinedButton(onClick = onBackup, modifier = Modifier.fillMaxWidth()) { Icon(Icons.Rounded.Backup, null); Spacer(Modifier.width(8.dp)); Text("Export JSON backup") }
                OutlinedButton(onClick = onRestore, modifier = Modifier.fillMaxWidth()) { Icon(Icons.Rounded.Restore, null); Spacer(Modifier.width(8.dp)); Text("Restore JSON backup") }
                OutlinedButton(onClick = onCsv, modifier = Modifier.fillMaxWidth()) { Icon(Icons.Rounded.FileDownload, null); Spacer(Modifier.width(8.dp)); Text("Export transactions as CSV") }
            }
        }
        Card(shape = RoundedCornerShape(22.dp), modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(17.dp)) {
                Text("Privacy by design", fontWeight = FontWeight.SemiBold)
                Text("No bank linking, payment processing, transfers, cloud account, ads, subscriptions, or Pro features.", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

@Composable
private fun ProfileScreen(count: Int, income: Long, expenses: Long) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Card(shape = RoundedCornerShape(24.dp), modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(20.dp)) {
                Icon(Icons.Rounded.AccountCircle, null, tint = WalletBlue, modifier = Modifier.size(48.dp))
                Text("Your Wallet", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Text("Personal, local-first expense tracking", color = MaterialTheme.colorScheme.onSurfaceVariant)
                Divider(Modifier.padding(vertical = 12.dp))
                Text("Transactions recorded: $count")
                Text("Income recorded: ${formatRupees(income)}")
                Text("Expenses recorded: ${formatRupees(expenses)}")
            }
        }
        Text("No sign-in or cloud account is configured. Your records remain in the app's local database.", color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

private fun sameCalendarDay(first: Long, second: Long): Boolean {
    val a = Calendar.getInstance().apply { timeInMillis = first }
    val b = Calendar.getInstance().apply { timeInMillis = second }
    return a.get(Calendar.YEAR) == b.get(Calendar.YEAR) && a.get(Calendar.DAY_OF_YEAR) == b.get(Calendar.DAY_OF_YEAR)
}

private fun matchesPeriod(time: Long, period: String): Boolean = when (period) {
    "This month" -> inMonth(time, 0)
    "Last month" -> inMonth(time, -1)
    else -> true
}

private fun inMonth(time: Long, offset: Int): Boolean {
    val target = Calendar.getInstance().apply { add(Calendar.MONTH, offset) }
    val start = (target.clone() as Calendar).apply { set(Calendar.DAY_OF_MONTH, 1); set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0) }.timeInMillis
    val end = (target.clone() as Calendar).apply { set(Calendar.DAY_OF_MONTH, getActualMaximum(Calendar.DAY_OF_MONTH)); set(Calendar.HOUR_OF_DAY, 23); set(Calendar.MINUTE, 59); set(Calendar.SECOND, 59); set(Calendar.MILLISECOND, 999) }.timeInMillis
    return time in start..end
}

private fun transactionsToCsv(items: List<WalletTransaction>): String {
    fun cell(value: String) = "\"" + value.replace("\"", "\"\"") + "\""
    return buildString {
        appendLine("id,title,amount_inr,category,type,payment_method,date_millis,note")
        items.forEach { item ->
            appendLine(listOf(item.id.toString(), cell(item.title), String.format(Locale.US, "%.2f", item.amountPaise / 100.0), cell(item.category), cell(item.type), cell(item.paymentMethod), item.dateMillis.toString(), cell(item.note)).joinToString(","))
        }
    }
}

private fun createBackup(items: List<WalletTransaction>, budgets: List<CategoryBudget>): String {
    val root = JSONObject().put("format", "wallet-backup").put("version", 1)
    val txArray = JSONArray()
    items.forEach { item ->
        txArray.put(JSONObject().put("id", item.id).put("title", item.title).put("amountPaise", item.amountPaise)
            .put("category", item.category).put("type", item.type).put("paymentMethod", item.paymentMethod)
            .put("dateMillis", item.dateMillis).put("note", item.note).put("updatedAtMillis", item.updatedAtMillis))
    }
    val budgetArray = JSONArray()
    budgets.forEach { budget -> budgetArray.put(JSONObject().put("category", budget.category).put("limitPaise", budget.limitPaise)) }
    root.put("transactions", txArray).put("budgets", budgetArray)
    return root.toString(2)
}

private fun parseBackup(json: String): Pair<List<WalletTransaction>, List<CategoryBudget>> {
    val root = JSONObject(json)
    require(root.optString("format") == "wallet-backup") { "Not a Wallet backup" }
    require(root.optInt("version") == 1) { "Unsupported backup version" }
    val txArray = root.getJSONArray("transactions")
    val transactions = (0 until txArray.length()).map { index ->
        val item = txArray.getJSONObject(index)
        WalletTransaction(
            id = item.optLong("id", 0),
            title = item.getString("title"),
            amountPaise = item.getLong("amountPaise"),
            category = item.getString("category"),
            type = item.getString("type"),
            paymentMethod = item.getString("paymentMethod"),
            dateMillis = item.optLong("dateMillis", System.currentTimeMillis()),
            note = item.optString("note", ""),
            updatedAtMillis = item.optLong("updatedAtMillis", 0)
        )
    }
    val budgetArray = root.optJSONArray("budgets") ?: JSONArray()
    val budgets = (0 until budgetArray.length()).map { index ->
        val item = budgetArray.getJSONObject(index)
        CategoryBudget(item.getString("category"), item.getLong("limitPaise"))
    }
    return transactions to budgets
}
