package com.wallet.expensetracker

import android.app.Activity
import android.app.DatePickerDialog
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import com.wallet.expensetracker.data.CategoryBudget
import com.wallet.expensetracker.data.WalletTransaction
import com.wallet.expensetracker.data.budgetProgress
import com.wallet.expensetracker.data.categoryExpenseTotals
import com.wallet.expensetracker.data.isInMonth
import com.wallet.expensetracker.data.monthRange
import com.wallet.expensetracker.data.monthKey
import com.wallet.expensetracker.data.monthlyCashFlow
import com.wallet.expensetracker.data.summarizeMoney
import com.wallet.expensetracker.ui.WalletColors
import com.wallet.expensetracker.ui.WalletTheme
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
        WindowCompat.setDecorFitsSystemWindows(window, true)
        setContent { WalletApp() }
    }
}

private val walletCategories = listOf("Food", "Travel", "Shopping", "Bills", "Entertainment", "Health", "Education", "Salary", "Other")

@Composable
fun WalletApp(vm: WalletViewModel = viewModel()) {
    val context = LocalContext.current
    val view = LocalView.current
    val preferences = remember { context.getSharedPreferences("wallet_preferences", 0) }
    var themeMode by remember { mutableStateOf(preferences.getString("theme_mode", if (preferences.getBoolean("dark_theme", false)) "dark" else "light") ?: "system") }
    var onboardingComplete by remember { mutableStateOf(preferences.getBoolean("onboarding_complete", false)) }
    val dark = when (themeMode) {
        "dark" -> true
        "light" -> false
        else -> androidx.compose.foundation.isSystemInDarkTheme()
    }
    val transactions by vm.transactions.collectAsState()
    val budgets by vm.budgets.collectAsState()
    var tab by remember { mutableStateOf("Home") }
    var showAdd by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<WalletTransaction?>(null) }
    var addType by remember { mutableStateOf("Expense") }
    var showSettings by remember { mutableStateOf(false) }
    var showProfile by remember { mutableStateOf(false) }
    var pendingBackup by remember { mutableStateOf("") }
    var pendingRestore by remember { mutableStateOf<Pair<List<WalletTransaction>, List<CategoryBudget>>?>(null) }

    val total = remember(transactions) { summarizeMoney(transactions) }
    val backupLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri: Uri? ->
        if (uri != null) runCatching {
            context.contentResolver.openOutputStream(uri)?.bufferedWriter()?.use { writer ->
                requireNotNull(writer) { "Unable to open the destination file" }.write(pendingBackup)
            } ?: error("Unable to open the destination file")
        }.onSuccess {
            Toast.makeText(context, "Backup saved successfully", Toast.LENGTH_SHORT).show()
        }.onFailure {
            Toast.makeText(context, "Could not save backup: " + (it.message ?: "Unknown error"), Toast.LENGTH_LONG).show()
        }
    }
    val csvLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri: Uri? ->
        if (uri != null) runCatching {
            val csv = transactionsToCsv(transactions)
            context.contentResolver.openOutputStream(uri)?.bufferedWriter()?.use { writer ->
                requireNotNull(writer) { "Unable to open the destination file" }.write(csv)
            } ?: error("Unable to open the destination file")
        }.onSuccess {
            Toast.makeText(context, "CSV exported successfully", Toast.LENGTH_SHORT).show()
        }.onFailure {
            Toast.makeText(context, "Could not export CSV: " + (it.message ?: "Unknown error"), Toast.LENGTH_LONG).show()
        }
    }
    val restoreLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) runCatching {
            val json = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                ?: error("Unable to read selected file")
            require(json.length <= 20_000_000) { "Backup file is too large" }
            parseBackup(json)
        }.onSuccess { parsed ->
            pendingRestore = parsed
        }.onFailure {
            Toast.makeText(context, "Invalid backup: " + (it.message ?: "Unknown error"), Toast.LENGTH_LONG).show()
        }
    }

    SideEffect {
        val activity = view.context as? Activity
        activity?.window?.let { window ->
            window.statusBarColor = (if (dark) WalletColors.DarkBackground else WalletColors.LightBackground).toArgb()
            window.navigationBarColor = (if (dark) WalletColors.DarkBackground else WalletColors.LightBackground).toArgb()
            val controller = WindowInsetsControllerCompat(window, view)
            controller.isAppearanceLightStatusBars = !dark
            controller.isAppearanceLightNavigationBars = !dark
        }
    }

    BackHandler(enabled = showSettings || showProfile) {
        showSettings = false
        showProfile = false
    }
    WalletTheme(darkTheme = dark) {
        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            bottomBar = {
                if (onboardingComplete) {
                    WalletBottomBar(
                        selected = tab,
                        onSelect = { destination ->
                            if (destination == "Add") {
                                editing = null
                                addType = "Expense"
                                showAdd = true
                            } else {
                                tab = destination
                                showSettings = false
                                showProfile = false
                            }
                        }
                    )
                }
            }
        ) { scaffoldPadding ->
            if (!onboardingComplete) {
                OnboardingScreen(
                    modifier = Modifier.fillMaxSize().padding(scaffoldPadding),
                    onContinue = {
                        preferences.edit().putBoolean("onboarding_complete", true).apply()
                        onboardingComplete = true
                    }
                )
            } else {
            Column(
                Modifier.fillMaxSize()
                    .padding(scaffoldPadding)
                    .padding(horizontal = 20.dp)
            ) {
                AppHeader(
                    title = when {
                        showSettings -> "Settings"
                        showProfile -> "Profile"
                        else -> tab
                    },
                    onProfile = { showProfile = !showProfile; showSettings = false },
                    onSettings = { showSettings = !showSettings; showProfile = false }
                )
                when {
                    showSettings -> SettingsScreen(
                        modifier = Modifier.weight(1f),
                        themeMode = themeMode,
                        onThemeChange = {
                            themeMode = it
                            preferences.edit().putString("theme_mode", it).remove("dark_theme").apply()
                        },
                        onBackup = {
                            pendingBackup = createBackup(transactions, budgets)
                            backupLauncher.launch("wallet-backup.json")
                        },
                        onRestore = { restoreLauncher.launch(arrayOf("application/json", "text/json", "*/*")) },
                        onCsv = { csvLauncher.launch("wallet-transactions.csv") }
                    )
                    showProfile -> ProfileScreen(Modifier.weight(1f), total)
                    tab == "Home" -> HomeScreen(
                        modifier = Modifier.weight(1f),
                        transactions = transactions,
                        budgets = budgets,
                        onAddExpense = { addType = "Expense"; editing = null; showAdd = true },
                        onAddIncome = { addType = "Income"; editing = null; showAdd = true },
                        onEdit = { editing = it; addType = it.type; showAdd = true },
                        onDelete = vm::delete,
                        onSeeAll = { tab = "Activity" },
                        onBudget = { tab = "Budget" }
                    )
                    tab == "Activity" -> ActivityScreen(
                        modifier = Modifier.weight(1f),
                        transactions = transactions,
                        onEdit = { editing = it; addType = it.type; showAdd = true },
                        onDelete = vm::delete
                    )
                    tab == "Budget" -> BudgetScreen(
                        modifier = Modifier.weight(1f),
                        budgets = budgets,
                        transactions = transactions,
                        onSave = vm::budget,
                        onRemove = vm::removeBudget
                    )
                    else -> InsightsScreen(Modifier.weight(1f), transactions)
                }
            }
            }
        }

        if (onboardingComplete && showAdd) {
            TransactionSheet(
                initial = editing,
                initialType = addType,
                onDismiss = { showAdd = false; editing = null },
                onSave = { original, title, amount, category, type, method, note, dateMillis ->
                    if (original == null) vm.add(title, amount, category, type, method, note, dateMillis)
                    else vm.update(original, title, amount, category, type, method, note, dateMillis)
                    showAdd = false
                    editing = null
                    Toast.makeText(context, if (original == null) "Transaction saved" else "Transaction updated", Toast.LENGTH_SHORT).show()
                }
            )
        }

        if (onboardingComplete) pendingRestore?.let { parsed ->
            AlertDialog(
                onDismissRequest = { pendingRestore = null },
                icon = { Icon(Icons.Rounded.Restore, contentDescription = null) },
                title = { Text("Replace current Wallet data?") },
                text = {
                    Text("This backup contains " + parsed.first.size + " transactions and " + parsed.second.size +
                        " budgets. Restoring it will replace all current transactions and budgets on this device. Export a backup first if you need to keep them.")
                },
                confirmButton = {
                    TextButton(onClick = {
                        vm.restore(parsed.first, parsed.second) { success, error ->
                            Toast.makeText(context, if (success) "Backup restored" else (error ?: "Restore failed"), Toast.LENGTH_LONG).show()
                        }
                        pendingRestore = null
                    }) { Text("Replace and restore", color = MaterialTheme.colorScheme.error) }
                },
                dismissButton = { TextButton(onClick = { pendingRestore = null }) { Text("Cancel") } }
            )
        }
    }
}

@Composable
private fun OnboardingScreen(modifier: Modifier, onContinue: () -> Unit) {
    Column(
        modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).padding(horizontal = 25.dp, vertical = 28.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Column {
            Image(painterResource(R.drawable.ic_wallet_mark), contentDescription = "Wallet logo", modifier = Modifier.size(76.dp))
            Text("A clearer view of your money.", style = MaterialTheme.typography.displayMedium, modifier = Modifier.padding(top = 28.dp))
            Text(
                "A thoughtful place to record what comes in, what goes out, and what matters next.",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 12.dp)
            )
            Spacer(Modifier.height(28.dp))
            OnboardingPoint(Icons.Rounded.EditNote, "Simple by design", "Add income and expenses in a few moments.")
            OnboardingPoint(Icons.Rounded.Insights, "Understand your habits", "See real spending patterns and category budgets.")
            OnboardingPoint(Icons.Rounded.Shield, "Private by default", "Your financial records stay on this device.")
        }
        Column {
            Button(onClick = onContinue, modifier = Modifier.fillMaxWidth().height(54.dp), shape = RoundedCornerShape(17.dp)) {
                Text("Get started")
            }
            Text(
                "No sign-up · No bank connection · No payment processing",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.fillMaxWidth().padding(top = 13.dp),
                textAlign = androidx.compose.ui.text.style.TextAlign.Center
            )
        }
    }
}

@Composable
private fun OnboardingPoint(icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, description: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 11.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(44.dp).clip(RoundedCornerShape(15.dp)).background(MaterialTheme.colorScheme.surfaceVariant), contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(21.dp))
        }
        Column(Modifier.padding(start = 13.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun AppHeader(title: String, onProfile: () -> Unit, onSettings: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Image(
            painter = painterResource(R.drawable.ic_wallet_mark),
            contentDescription = "Wallet",
            modifier = Modifier.size(42.dp)
        )
        Column(Modifier.weight(1f).padding(start = 11.dp)) {
            Text("WALLET", style = MaterialTheme.typography.titleMedium, letterSpacing = 1.8.sp, color = MaterialTheme.colorScheme.primary)
            Text(title, style = MaterialTheme.typography.headlineMedium)
        }
        IconButton(onClick = onProfile) {
            Icon(Icons.Rounded.AccountCircle, contentDescription = "Profile", tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        IconButton(onClick = onSettings) {
            Icon(Icons.Rounded.Settings, contentDescription = "Settings", tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun WalletBottomBar(selected: String, onSelect: (String) -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 9.dp),
        shape = RoundedCornerShape(26.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.98f),
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.75f)),
        shadowElevation = 7.dp,
        tonalElevation = 2.dp
    ) {
        Row(
            Modifier.fillMaxWidth().height(72.dp).padding(horizontal = 7.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            BottomItem("Home", Icons.Rounded.Home, selected == "Home", Modifier.weight(1f)) { onSelect("Home") }
            BottomItem("Activity", Icons.Rounded.ReceiptLong, selected == "Activity", Modifier.weight(1f)) { onSelect("Activity") }
            Column(
                Modifier.weight(1f).fillMaxHeight().clickable { onSelect("Add") },
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Box(
                    Modifier.size(42.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = "Add transaction", tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(25.dp))
                }
                Text("Add", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = 2.dp))
            }
            BottomItem("Budget", Icons.Rounded.PieChart, selected == "Budget", Modifier.weight(1f)) { onSelect("Budget") }
            BottomItem("Insights", Icons.Rounded.Insights, selected == "Insights", Modifier.weight(1f)) { onSelect("Insights") }
        }
    }
}

@Composable
private fun BottomItem(label: String, icon: androidx.compose.ui.graphics.vector.ImageVector, selected: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Column(
        modifier.fillMaxHeight().clip(RoundedCornerShape(18.dp))
            .background(if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.09f) else Color.Transparent)
            .clickable(onClick = onClick).padding(vertical = 5.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(icon, contentDescription = label, tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(21.dp))
        Text(label, style = MaterialTheme.typography.labelMedium, color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
    }
}

@Composable
private fun HomeScreen(
    modifier: Modifier,
    transactions: List<WalletTransaction>,
    budgets: List<CategoryBudget>,
    onAddExpense: () -> Unit,
    onAddIncome: () -> Unit,
    onEdit: (WalletTransaction) -> Unit,
    onDelete: (WalletTransaction) -> Unit,
    onSeeAll: () -> Unit,
    onBudget: () -> Unit
) {
    val now = remember { System.currentTimeMillis() }
    val month = remember(transactions) { summarizeMoney(transactions.filter { it.dateMillis in monthRange() }) }
    val total = remember(transactions) { summarizeMoney(transactions) }
    val dateLabel = remember { SimpleDateFormat("EEEE, d MMMM", Locale.getDefault()).format(Date()) }
    val currentMonthKey = remember { monthKey() }
    val currentBudgets = remember(budgets, currentMonthKey) { budgets.filter { it.monthKey == currentMonthKey } }
    val spendingByCategory = remember(transactions) { categoryExpenseTotals(transactions, monthRange()) }
    LazyColumn(
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(bottom = 18.dp),
        verticalArrangement = Arrangement.spacedBy(15.dp)
    ) {
        item {
            Column(Modifier.padding(top = 3.dp)) {
                Text(greeting(), style = MaterialTheme.typography.headlineLarge)
                Text(dateLabel, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        item { BalancePanel(total.netPaise, month.netPaise) }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(11.dp)) {
                MoneyMetric("Income this month", month.incomePaise, WalletColors.MintStrong, Modifier.weight(1f))
                MoneyMetric("Spent this month", month.expensePaise, WalletColors.Coral, Modifier.weight(1f))
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                QuickAction("Add expense", Icons.Rounded.ArrowUpward, Modifier.weight(1f), onAddExpense)
                QuickAction("Add income", Icons.Rounded.ArrowDownward, Modifier.weight(1f), onAddIncome)
            }
        }
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Budget pulse", style = MaterialTheme.typography.titleLarge)
                    Text("Your category limits this month", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                TextButton(onClick = onBudget) { Text("View all") }
            }
        }
        if (currentBudgets.isEmpty()) {
            item { EmptyPanel("No budgets yet", "Set a category limit to keep monthly spending in view.", "Create budget", onBudget) }
        } else {
            items(currentBudgets.take(2), key = { "home-budget-" + it.monthKey + "-" + it.category }) { budget ->
                val spent = spendingByCategory[budget.category] ?: 0L
                BudgetProgressCard(budget, spent, compact = true, onEdit = onBudget, onDelete = onBudget)
            }
        }
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Recent activity", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                TextButton(onClick = onSeeAll) { Text("See all") }
            }
        }
        if (transactions.isEmpty()) {
            item { EmptyPanel("A clearer picture starts here", "Add your first transaction. Wallet keeps it on this device.", "Add transaction", onAddExpense) }
        } else {
            items(transactions.take(5), key = { it.id }) { item ->
                TransactionRow(item, onEdit, onDelete)
            }
        }
    }
}

private fun greeting(): String {
    val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
    return when {
        hour < 12 -> "Good morning"
        hour < 17 -> "Good afternoon"
        else -> "Good evening"
    }
}

@Composable
private fun BalancePanel(netPaise: Long, monthNetPaise: Long) {
    Box(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp))
            .background(Brush.linearGradient(listOf(WalletColors.ForestDeep, WalletColors.Forest, Color(0xFF286B54))))
            .padding(22.dp)
    ) {
        Column {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("TRACKED BALANCE", color = Color.White.copy(alpha = 0.72f), style = MaterialTheme.typography.labelLarge, letterSpacing = 1.2.sp)
                Icon(Icons.Rounded.AccountBalanceWallet, contentDescription = null, tint = WalletColors.Mint, modifier = Modifier.size(21.dp))
            }
            Text(
                formatRupees(netPaise),
                color = Color.White,
                style = MaterialTheme.typography.displayMedium,
                modifier = Modifier.padding(top = 9.dp),
                maxLines = 1
            )
            Text("Income minus expenses recorded in Wallet", color = Color.White.copy(alpha = 0.72f), style = MaterialTheme.typography.bodySmall)
            Spacer(Modifier.height(18.dp))
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
                    .background(Color.White.copy(alpha = 0.10f)).padding(horizontal = 13.dp, vertical = 11.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(if (monthNetPaise >= 0) Icons.Rounded.TrendingUp else Icons.Rounded.TrendingDown, contentDescription = null, tint = WalletColors.Mint, modifier = Modifier.size(19.dp))
                Text("  This month's net", color = Color.White.copy(alpha = 0.8f), style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                Text(formatRupees(monthNetPaise), color = Color.White, style = MaterialTheme.typography.titleMedium)
            }
        }
    }
}

@Composable
private fun MoneyMetric(label: String, amount: Long, accent: Color, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(21.dp),
        color = MaterialTheme.colorScheme.surface,
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.75f))
    ) {
        Column(Modifier.padding(15.dp)) {
            Box(Modifier.size(7.dp).clip(CircleShape).background(accent))
            Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 10.dp))
            Text(formatRupees(amount), style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface, maxLines = 1)
        }
    }
}

@Composable
private fun QuickAction(label: String, icon: androidx.compose.ui.graphics.vector.ImageVector, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Surface(
        modifier = modifier.clickable(onClick = onClick),
        shape = RoundedCornerShape(17.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
    ) {
        Row(Modifier.padding(horizontal = 13.dp, vertical = 13.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(19.dp))
            Text(label, style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(start = 8.dp))
        }
    }
}

@Composable
private fun TransactionRow(
    item: WalletTransaction,
    onEdit: (WalletTransaction) -> Unit,
    onDelete: (WalletTransaction) -> Unit
) {
    var confirmDelete by remember(item.id) { mutableStateOf(false) }
    Surface(
        modifier = Modifier.fillMaxWidth().clickable { onEdit(item) },
        shape = RoundedCornerShape(19.dp),
        color = MaterialTheme.colorScheme.surface,
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
    ) {
        Row(
            Modifier.padding(horizontal = 13.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                Modifier.size(43.dp).clip(RoundedCornerShape(15.dp))
                    .background(if (item.type == "Income") WalletColors.Mint.copy(alpha = 0.55f) else MaterialTheme.colorScheme.surfaceVariant),
                contentAlignment = Alignment.Center
            ) {
                Icon(categoryIcon(item.category), contentDescription = item.category, tint = if (item.type == "Income") WalletColors.Forest else MaterialTheme.colorScheme.primary, modifier = Modifier.size(21.dp))
            }
            Column(Modifier.weight(1f).padding(start = 11.dp)) {
                Text(item.title, style = MaterialTheme.typography.titleMedium, maxLines = 1)
                Text(
                    item.category + "  ·  " + item.paymentMethod + "  ·  " + SimpleDateFormat("d MMM", Locale.getDefault()).format(Date(item.dateMillis)),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    (if (item.type == "Income") "+" else "−") + formatRupees(item.amountPaise),
                    style = MaterialTheme.typography.titleMedium,
                    color = if (item.type == "Income") WalletColors.MintStrong else MaterialTheme.colorScheme.onSurface,
                    maxLines = 1
                )
                Row {
                    IconButton(onClick = { onEdit(item) }, modifier = Modifier.size(28.dp)) {
                        Icon(Icons.Rounded.Edit, contentDescription = "Edit", modifier = Modifier.size(15.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    IconButton(onClick = { confirmDelete = true }, modifier = Modifier.size(28.dp)) {
                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete", modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            icon = { Icon(Icons.Rounded.DeleteOutline, contentDescription = null) },
            title = { Text("Delete transaction?") },
            text = { Text("This permanently removes " + item.title + " from this device.") },
            confirmButton = {
                TextButton(onClick = { onDelete(item); confirmDelete = false }) { Text("Delete", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } }
        )
    }
}

private fun categoryIcon(category: String): androidx.compose.ui.graphics.vector.ImageVector = when (category.lowercase(Locale.ROOT)) {
    "food" -> Icons.Rounded.Restaurant
    "travel" -> Icons.Rounded.DirectionsCar
    "shopping" -> Icons.Rounded.ShoppingBag
    "bills" -> Icons.Rounded.Receipt
    "entertainment" -> Icons.Rounded.Movie
    "health" -> Icons.Rounded.LocalHospital
    "education" -> Icons.Rounded.School
    "salary" -> Icons.Rounded.Work
    else -> Icons.Rounded.Category
}

@Composable
private fun ActivityScreen(
    modifier: Modifier,
    transactions: List<WalletTransaction>,
    onEdit: (WalletTransaction) -> Unit,
    onDelete: (WalletTransaction) -> Unit
) {
    val context = LocalContext.current
    var query by remember { mutableStateOf("") }
    var type by remember { mutableStateOf("All") }
    var period by remember { mutableStateOf("This month") }
    var category by remember { mutableStateOf("All") }
    var method by remember { mutableStateOf("All") }
    var chosenDate by remember { mutableStateOf<Long?>(null) }
    val filtered = remember(transactions, query, type, period, category, method, chosenDate) {
        transactions.filter { item ->
            val textMatch = query.isBlank() || item.title.contains(query, true) || item.note.contains(query, true) || item.category.contains(query, true)
            val typeMatch = type == "All" || item.type == type
            val dateMatch = chosenDate?.let { sameCalendarDay(item.dateMillis, it) } ?: matchesPeriod(item.dateMillis, period)
            val categoryMatch = category == "All" || item.category == category
            val methodMatch = method == "All" || item.paymentMethod == method
            textMatch && typeMatch && dateMatch && categoryMatch && methodMatch
        }
    }
    val totalExpenses = filtered.filter { it.type == "Expense" }.sumOf { it.amountPaise }
    val totalIncome = filtered.filter { it.type == "Income" }.sumOf { it.amountPaise }

    LazyColumn(modifier = modifier.fillMaxWidth(), contentPadding = PaddingValues(bottom = 18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text("Search transactions") },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                trailingIcon = if (query.isNotEmpty()) ({ IconButton(onClick = { query = "" }) { Icon(Icons.Rounded.Close, contentDescription = "Clear search") } }) else null,
                singleLine = true,
                shape = RoundedCornerShape(16.dp)
            )
        }
        item {
            Text("Transaction type", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            FilterRow(listOf("All", "Expense", "Income"), type) { type = it }
        }
        item {
            Text("Time period", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            FilterRow(listOf("All time", "This month", "Last month"), period) { period = it; chosenDate = null }
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedButton(onClick = {
                    val cal = Calendar.getInstance()
                    DatePickerDialog(context, { _, year, month, day ->
                        chosenDate = Calendar.getInstance().apply {
                            set(year, month, day, 0, 0, 0)
                            set(Calendar.MILLISECOND, 0)
                        }.timeInMillis
                    }, cal.get(Calendar.YEAR), cal.get(Calendar.MONTH), cal.get(Calendar.DAY_OF_MONTH)).show()
                }) {
                    Icon(Icons.Rounded.CalendarMonth, contentDescription = null, modifier = Modifier.size(17.dp))
                    Text("  " + (chosenDate?.let { SimpleDateFormat("d MMM yyyy", Locale.getDefault()).format(Date(it)) } ?: "Choose date"))
                }
                if (chosenDate != null) TextButton(onClick = { chosenDate = null }) { Text("Clear date") }
            }
        }
        item {
            Text("Payment method", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            FilterRow(listOf("All", "UPI", "Cash"), method) { method = it }
        }
        item {
            Text("Category", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            FilterRow(listOf("All") + transactions.map { it.category }.distinct().sorted(), category) { category = it }
        }
        item {
            Surface(shape = RoundedCornerShape(17.dp), color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)) {
                Row(Modifier.fillMaxWidth().padding(14.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                    Column {
                        Text(filtered.size.toString() + " transactions", style = MaterialTheme.typography.titleMedium)
                        Text("Income " + formatRupees(totalIncome) + "  ·  Spent " + formatRupees(totalExpenses), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    if (type != "Income") Text(formatRupees(totalExpenses), style = MaterialTheme.typography.titleMedium)
                    else Text(formatRupees(totalIncome), style = MaterialTheme.typography.titleMedium, color = WalletColors.MintStrong)
                }
            }
        }
        if (filtered.isEmpty()) {
            item { EmptyPanel("No matching transactions", "Try another search or clear one of the filters.", "Clear filters") {
                query = ""; type = "All"; period = "All time"; category = "All"; method = "All"; chosenDate = null
            } }
        } else {
            items(filtered, key = { it.id }) { item -> TransactionRow(item, onEdit, onDelete) }
        }
    }
}

@Composable
private fun FilterRow(options: List<String>, selected: String, onSelected: (String) -> Unit) {
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(7.dp)
    ) {
        options.forEach { option ->
            FilterChip(
                selected = selected == option,
                onClick = { onSelected(option) },
                label = { Text(option) },
                shape = RoundedCornerShape(13.dp)
            )
        }
    }
}

@Composable
private fun BudgetScreen(
    modifier: Modifier,
    budgets: List<CategoryBudget>,
    transactions: List<WalletTransaction>,
    onSave: (String, String, String) -> Unit,
    onRemove: (String, String) -> Unit
) {
    var monthOffset by remember { mutableIntStateOf(0) }
    val range = remember(monthOffset) { monthRange(monthOffset = monthOffset) }
    val selectedMonthKey = remember(monthOffset) { monthKey(monthOffset = monthOffset) }
    val monthBudgets = remember(budgets, selectedMonthKey) { budgets.filter { it.monthKey == selectedMonthKey } }
    val spending = remember(transactions, range) { categoryExpenseTotals(transactions, range) }
    val totalSpent = remember(transactions, range) { transactions.filter { it.type == "Expense" && it.dateMillis in range }.sumOf { it.amountPaise } }
    val totalBudget = monthBudgets.sumOf { it.limitPaise }
    var editing by remember { mutableStateOf<CategoryBudget?>(null) }
    var showEditor by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf<String?>(null) }

    LazyColumn(modifier = modifier.fillMaxWidth(), contentPadding = PaddingValues(bottom = 18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Text("Make room for what matters.", style = MaterialTheme.typography.headlineMedium)
            Text("Plan a limit. Track your progress.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        item {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { monthOffset -= 1 }) { Icon(Icons.Rounded.ChevronLeft, contentDescription = "Previous month") }
                Text(monthTitle(monthOffset), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                IconButton(onClick = { monthOffset += 1 }, enabled = monthOffset < 0) { Icon(Icons.Rounded.ChevronRight, contentDescription = "Next month") }
            }
        }
        item {
            Surface(shape = RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.surface, border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
                Column(Modifier.fillMaxWidth().padding(18.dp)) {
                    Text("MONTHLY SPENDING", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, letterSpacing = 1.sp)
                    Text(formatRupees(totalSpent), style = MaterialTheme.typography.displayMedium, modifier = Modifier.padding(top = 5.dp))
                    Text(if (totalBudget > 0) "Across " + monthBudgets.size + " category budgets" else "No monthly limits set yet", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (totalBudget > 0) {
                        val ratio = (totalSpent.toDouble() / totalBudget.toDouble()).toFloat().coerceIn(0f, 1f)
                        LinearProgressIndicator(progress = { ratio }, modifier = Modifier.fillMaxWidth().padding(top = 14.dp).height(7.dp).clip(CircleShape))
                        Text(formatRupees((totalBudget - totalSpent).coerceAtLeast(0)) + " budget remaining", style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 8.dp))
                    }
                }
            }
        }
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Category budgets", style = MaterialTheme.typography.titleLarge)
                    Text("Progress updates from recorded expenses", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Button(onClick = { editing = null; showEditor = true }, shape = RoundedCornerShape(14.dp), contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp)) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(17.dp))
                    Text("  Add")
                }
            }
        }
        if (monthBudgets.isEmpty()) {
            item { EmptyPanel("No limits for this month", "Create a category budget for " + monthTitle(monthOffset) + ". Limits from other months stay separate.", "Create a budget") { editing = null; showEditor = true } }
        } else {
            items(monthBudgets, key = { it.monthKey + "-" + it.category }) { budget ->
                BudgetProgressCard(
                    budget = budget,
                    spent = spending[budget.category] ?: 0L,
                    compact = false,
                    onEdit = { editing = budget; showEditor = true },
                    onDelete = { deleting = budget.category }
                )
            }
        }
    }

    if (showEditor) {
        BudgetEditorDialog(
            initial = editing,
            onDismiss = { showEditor = false },
            onSave = { category, amount -> onSave(category, selectedMonthKey, amount); showEditor = false }
        )
    }
    deleting?.let { category ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text("Remove budget?") },
            text = { Text("This removes the " + monthTitle(monthOffset) + " limit for " + category + ". Your transactions remain unchanged.") },
            confirmButton = { TextButton(onClick = { onRemove(category, selectedMonthKey); deleting = null }) { Text("Remove", color = MaterialTheme.colorScheme.error) } },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text("Cancel") } }
        )
    }
}

@Composable
private fun BudgetProgressCard(
    budget: CategoryBudget,
    spent: Long,
    compact: Boolean,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val progress = budgetProgress(spent, budget.limitPaise)
    Surface(
        shape = RoundedCornerShape(19.dp),
        color = MaterialTheme.colorScheme.surface,
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f))
    ) {
        Column(Modifier.fillMaxWidth().padding(15.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(37.dp).clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surfaceVariant), contentAlignment = Alignment.Center) {
                    Icon(categoryIcon(budget.category), contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                }
                Column(Modifier.weight(1f).padding(start = 10.dp)) {
                    Text(budget.category, style = MaterialTheme.typography.titleMedium)
                    Text(formatRupees(spent) + " of " + formatRupees(budget.limitPaise), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (!compact) {
                    IconButton(onClick = onEdit) { Icon(Icons.Rounded.Edit, contentDescription = "Edit budget", tint = MaterialTheme.colorScheme.onSurfaceVariant) }
                    IconButton(onClick = onDelete) { Icon(Icons.Rounded.DeleteOutline, contentDescription = "Remove budget", tint = MaterialTheme.colorScheme.onSurfaceVariant) }
                }
            }
            LinearProgressIndicator(
                progress = { progress.fraction },
                modifier = Modifier.fillMaxWidth().padding(top = 13.dp).height(7.dp).clip(CircleShape),
                color = if (progress.isOverLimit) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.surfaceVariant
            )
            Text(
                when {
                    progress.isOverLimit -> "Over budget by " + formatRupees(spent - budget.limitPaise)
                    progress.isNearLimit -> "You have used at least 80% of this limit"
                    else -> formatRupees(progress.remainingPaise) + " remaining"
                },
                style = MaterialTheme.typography.bodySmall,
                color = if (progress.isOverLimit) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 8.dp)
            )
        }
    }
}

@Composable
private fun BudgetEditorDialog(initial: CategoryBudget?, onDismiss: () -> Unit, onSave: (String, String) -> Unit) {
    var category by remember(initial?.category) { mutableStateOf(initial?.category ?: "Food") }
    var amount by remember(initial?.limitPaise) { mutableStateOf(initial?.limitPaise?.let { String.format(Locale.US, "%.2f", it / 100.0) } ?: "") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "Create category budget" else "Edit category budget") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(category, { category = it }, label = { Text("Category") }, singleLine = true, readOnly = initial != null)
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    walletCategories.forEach { option -> FilterChip(selected = category == option, onClick = { category = option }, enabled = initial == null, label = { Text(option) }) }
                }
                OutlinedTextField(amount, { amount = it }, label = { Text("Monthly limit (₹)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true)
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(category.trim(), amount) }, enabled = category.isNotBlank() && amount.toPaiseOrNull() != null) { Text("Save budget") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
private fun InsightsScreen(modifier: Modifier, transactions: List<WalletTransaction>) {
    val range = monthRange()
    val monthRows = remember(transactions) { transactions.filter { it.dateMillis in range } }
    val month = remember(monthRows) { summarizeMoney(monthRows) }
    val months = remember(transactions) { monthlyCashFlow(transactions, monthCount = 6) }
    val categories = remember(transactions) { categoryExpenseTotals(transactions, range).toList() }
    val maxCategory = (categories.maxOfOrNull { it.second } ?: 1L).coerceAtLeast(1L)
    val chartExpenseColor = MaterialTheme.colorScheme.primary
    Column(modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(bottom = 18.dp), verticalArrangement = Arrangement.spacedBy(13.dp)) {
        Column {
            Text("Your money, in perspective.", style = MaterialTheme.typography.headlineMedium)
            Text("Real insights from transactions you have recorded.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            MoneyMetric("Income", month.incomePaise, WalletColors.MintStrong, Modifier.weight(1f))
            MoneyMetric("Expenses", month.expensePaise, WalletColors.Coral, Modifier.weight(1f))
        }
        Surface(shape = RoundedCornerShape(22.dp), color = MaterialTheme.colorScheme.surface, border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
            Column(Modifier.fillMaxWidth().padding(17.dp)) {
                Text("Cash flow", style = MaterialTheme.typography.titleLarge)
                Text("Income and expenses · last six months", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Canvas(Modifier.fillMaxWidth().height(165.dp).padding(top = 14.dp)) {
                    val maximum = (months.maxOfOrNull { maxOf(it.incomePaise, it.expensePaise) } ?: 0L).coerceAtLeast(1L).toDouble()
                    val slot = size.width / months.size.coerceAtLeast(1)
                    val barWidth = (slot * 0.23f).coerceAtLeast(4f)
                    months.forEachIndexed { index, entry ->
                        val incomeHeight = (entry.incomePaise / maximum * (size.height - 8f)).toFloat().coerceAtLeast(if (entry.incomePaise > 0) 3f else 0f)
                        val expenseHeight = (entry.expensePaise / maximum * (size.height - 8f)).toFloat().coerceAtLeast(if (entry.expensePaise > 0) 3f else 0f)
                        val center = index * slot + slot / 2f
                        if (incomeHeight > 0) drawRoundRect(WalletColors.MintStrong, Offset(center - barWidth - 2f, size.height - incomeHeight), Size(barWidth, incomeHeight), CornerRadius(7f, 7f))
                        if (expenseHeight > 0) drawRoundRect(chartExpenseColor, Offset(center + 2f, size.height - expenseHeight), Size(barWidth, expenseHeight), CornerRadius(7f, 7f))
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    months.forEach { Text(it.label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                }
                Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                    LegendDot("Income", WalletColors.MintStrong)
                    LegendDot("Expenses", MaterialTheme.colorScheme.primary)
                }
                HorizontalDivider(Modifier.padding(vertical = 13.dp), color = MaterialTheme.colorScheme.outlineVariant)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("This month's net", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                    Text(formatRupees(month.netPaise), style = MaterialTheme.typography.titleLarge, color = if (month.netPaise >= 0) WalletColors.MintStrong else MaterialTheme.colorScheme.error)
                }
            }
        }
        Surface(shape = RoundedCornerShape(22.dp), color = MaterialTheme.colorScheme.surface, border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
            Column(Modifier.fillMaxWidth().padding(17.dp)) {
                Text("Where it goes", style = MaterialTheme.typography.titleLarge)
                Text("Expense categories this month", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (categories.isEmpty()) {
                    Text("No expenses recorded this month.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 16.dp))
                } else categories.forEach { (name, amount) ->
                    Column(Modifier.padding(top = 14.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(name, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                            Text(formatRupees(amount), style = MaterialTheme.typography.labelLarge)
                        }
                        LinearProgressIndicator(
                            progress = { amount.toFloat() / maxCategory.toFloat() },
                            modifier = Modifier.fillMaxWidth().padding(top = 7.dp).height(6.dp).clip(CircleShape)
                        )
                    }
                }
            }
        }
        Surface(shape = RoundedCornerShape(22.dp), color = MaterialTheme.colorScheme.surface, border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
            Column(Modifier.fillMaxWidth().padding(17.dp)) {
                Text("Payment mix", style = MaterialTheme.typography.titleLarge)
                Text("Expense totals by method this month", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                PaymentSplit("UPI", month.upiExpensePaise, month.expensePaise)
                PaymentSplit("Cash", month.cashExpensePaise, month.expensePaise)
            }
        }
    }
}

@Composable
private fun PaymentSplit(label: String, amount: Long, total: Long) {
    val fraction = if (total > 0) (amount.toDouble() / total).toFloat() else 0f
    Column(Modifier.padding(top = 13.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
            Text(formatRupees(amount) + "  ·  " + (fraction * 100).toInt() + "%", style = MaterialTheme.typography.labelLarge)
        }
        LinearProgressIndicator(progress = { fraction }, modifier = Modifier.fillMaxWidth().padding(top = 7.dp).height(6.dp).clip(CircleShape))
    }
}

@Composable
private fun LegendDot(label: String, color: Color) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(8.dp).clip(CircleShape).background(color))
        Text("  " + label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun SettingsScreen(
    modifier: Modifier,
    themeMode: String,
    onThemeChange: (String) -> Unit,
    onBackup: () -> Unit,
    onRestore: () -> Unit,
    onCsv: () -> Unit
) {
    Column(modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(bottom = 18.dp), verticalArrangement = Arrangement.spacedBy(13.dp)) {
        Column {
            Text("Make Wallet feel like yours.", style = MaterialTheme.typography.headlineMedium)
            Text("Your preferences are saved on this device.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        SettingsGroup("Appearance", Icons.Rounded.Palette) {
            Text("Theme", style = MaterialTheme.typography.titleMedium)
            Text("Choose how Wallet looks throughout the day.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                listOf("system" to "System", "light" to "Light", "dark" to "Dark").forEach { (value, label) ->
                    FilterChip(selected = themeMode == value, onClick = { onThemeChange(value) }, label = { Text(label) })
                }
            }
        }
        SettingsGroup("Your data", Icons.Rounded.FolderOpen) {
            Text("Keep a copy of your records or move them to another device.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            OutlinedButton(onClick = onBackup, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp)) {
                Icon(Icons.Rounded.Backup, contentDescription = null)
                Text("  Export JSON backup")
            }
            OutlinedButton(onClick = onRestore, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp)) {
                Icon(Icons.Rounded.Restore, contentDescription = null)
                Text("  Restore from JSON")
            }
            OutlinedButton(onClick = onCsv, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp)) {
                Icon(Icons.Rounded.FileDownload, contentDescription = null)
                Text("  Export transactions as CSV")
            }
        }
        SettingsGroup("Privacy", Icons.Rounded.Shield) {
            Text("Local by design", style = MaterialTheme.typography.titleMedium)
            Text("Your transactions and budgets stay in the local Room database on this device. Wallet does not connect to banks, move money, scan SMS, or use an online account.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        SettingsGroup("About Wallet", Icons.Rounded.Info) {
            SettingLine("Version", "1.1.0")
            SettingLine("Currency", "Indian Rupee · INR")
            SettingLine("Payment methods", "UPI and Cash")
            SettingLine("Storage", "On-device database")
        }
    }
}

@Composable
private fun SettingsGroup(title: String, icon: androidx.compose.ui.graphics.vector.ImageVector, content: @Composable ColumnScope.() -> Unit) {
    Surface(
        shape = RoundedCornerShape(21.dp),
        color = MaterialTheme.colorScheme.surface,
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(Modifier.fillMaxWidth().padding(17.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(19.dp))
                Text(title, style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(start = 9.dp))
            }
            content()
        }
    }
}

@Composable
private fun SettingLine(label: String, value: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
private fun ProfileScreen(modifier: Modifier, overview: com.wallet.expensetracker.data.MoneyOverview) {
    Column(modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(bottom = 18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Surface(
            shape = RoundedCornerShape(26.dp),
            color = MaterialTheme.colorScheme.surface,
            border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Column(Modifier.fillMaxWidth().padding(21.dp)) {
                Image(painterResource(R.drawable.ic_wallet_mark), contentDescription = "Wallet brand", modifier = Modifier.size(58.dp))
                Text("Your Wallet", style = MaterialTheme.typography.headlineMedium, modifier = Modifier.padding(top = 13.dp))
                Text("Personal money tracking, kept on this device.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                HorizontalDivider(Modifier.padding(vertical = 15.dp), color = MaterialTheme.colorScheme.outlineVariant)
                SettingLine("Transactions recorded", overview.transactionCount.toString())
                SettingLine("Total income recorded", formatRupees(overview.incomePaise))
                SettingLine("Total expenses recorded", formatRupees(overview.expensePaise))
            }
        }
        Surface(shape = RoundedCornerShape(21.dp), color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f)) {
            Column(Modifier.padding(17.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Lock, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Text("No account required", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(start = 9.dp))
                }
                Text("This version does not have an online account or authentication server. There is no email sign-in, password recovery, or cloud sync. Your saved financial records remain in the local database.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 8.dp))
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TransactionSheet(
    initial: WalletTransaction?,
    initialType: String,
    onDismiss: () -> Unit,
    onSave: (WalletTransaction?, String, String, String, String, String, String, Long) -> Unit
) {
    var title by remember(initial?.id) { mutableStateOf(initial?.title ?: "") }
    var amount by remember(initial?.id) { mutableStateOf(initial?.amountPaise?.let { String.format(Locale.US, "%.2f", it / 100.0) } ?: "") }
    var category by remember(initial?.id) { mutableStateOf(initial?.category ?: "Food") }
    var type by remember(initial?.id) { mutableStateOf(initial?.type ?: initialType) }
    var method by remember(initial?.id) { mutableStateOf(initial?.paymentMethod ?: "UPI") }
    var note by remember(initial?.id) { mutableStateOf(initial?.note ?: "") }
    var dateMillis by remember(initial?.id) { mutableLongStateOf(initial?.dateMillis ?: System.currentTimeMillis()) }
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        dragHandle = { BottomSheetDefaults.DragHandle(color = MaterialTheme.colorScheme.outline) }
    ) {
        Column(
            Modifier.fillMaxWidth().imePadding().navigationBarsPadding()
                .verticalScroll(rememberScrollState()).padding(horizontal = 22.dp).padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column {
                Text(if (initial == null) "New transaction" else "Edit transaction", style = MaterialTheme.typography.headlineMedium)
                Text("Record it once. Wallet keeps the numbers in sync.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = type == "Expense", onClick = { type = "Expense" }, label = { Text("Expense") }, modifier = Modifier.weight(1f))
                FilterChip(selected = type == "Income", onClick = { type = "Income" }, label = { Text("Income") }, modifier = Modifier.weight(1f))
            }
            Column {
                Text("AMOUNT", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, letterSpacing = 1.sp)
                OutlinedTextField(
                    value = amount,
                    onValueChange = { amount = it.filter { char -> char.isDigit() || char == '.' }.take(14) },
                    modifier = Modifier.fillMaxWidth(),
                    prefix = { Text("₹", style = MaterialTheme.typography.headlineMedium) },
                    placeholder = { Text("0.00") },
                    textStyle = MaterialTheme.typography.headlineMedium,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    shape = RoundedCornerShape(17.dp)
                )
                if (amount.isNotBlank() && amount.toPaiseOrNull() == null) {
                    Text("Enter a positive amount with up to two decimal places.", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
            }
            OutlinedTextField(
                value = title,
                onValueChange = { title = it.take(200) },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("What was it for?") },
                placeholder = { Text(if (type == "Expense") "e.g. Lunch" else "e.g. Monthly salary") },
                singleLine = true,
                shape = RoundedCornerShape(15.dp)
            )
            Column {
                Text("CATEGORY", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, letterSpacing = 0.8.sp)
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                    walletCategories.forEach { option ->
                        FilterChip(selected = category == option, onClick = { category = option }, label = { Text(option) })
                    }
                }
                OutlinedTextField(category, { category = it.take(80) }, modifier = Modifier.fillMaxWidth(), label = { Text("Or enter a category") }, singleLine = true, shape = RoundedCornerShape(15.dp))
            }
            Column {
                Text("PAYMENT METHOD", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, letterSpacing = 0.8.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = method == "UPI", onClick = { method = "UPI" }, label = { Icon(Icons.Rounded.QrCode, contentDescription = null, modifier = Modifier.size(16.dp)); Text("  UPI") })
                    FilterChip(selected = method == "Cash", onClick = { method = "Cash" }, label = { Icon(Icons.Rounded.Payments, contentDescription = null, modifier = Modifier.size(16.dp)); Text("  Cash") })
                }
            }
            OutlinedButton(
                onClick = {
                    val cal = Calendar.getInstance().apply { timeInMillis = dateMillis }
                    DatePickerDialog(context, { _, year, month, day ->
                        dateMillis = Calendar.getInstance().apply {
                            timeInMillis = dateMillis
                            set(Calendar.DAY_OF_MONTH, 1)
                            set(Calendar.YEAR, year)
                            set(Calendar.MONTH, month)
                            set(Calendar.DAY_OF_MONTH, day)
                        }.timeInMillis
                    }, cal.get(Calendar.YEAR), cal.get(Calendar.MONTH), cal.get(Calendar.DAY_OF_MONTH)).show()
                },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(15.dp)
            ) {
                Icon(Icons.Rounded.CalendarMonth, contentDescription = null)
                Text("  " + SimpleDateFormat("EEEE, d MMM yyyy", Locale.getDefault()).format(Date(dateMillis)))
            }
            OutlinedTextField(note, { note = it.take(500) }, modifier = Modifier.fillMaxWidth(), label = { Text("Note (optional)") }, singleLine = true, shape = RoundedCornerShape(15.dp))
            Button(
                onClick = { onSave(initial, title.trim(), amount, category.trim(), type, method, note.trim(), dateMillis) },
                enabled = title.isNotBlank() && amount.toPaiseOrNull() != null && category.isNotBlank(),
                modifier = Modifier.fillMaxWidth().height(52.dp),
                shape = RoundedCornerShape(16.dp)
            ) { Text(if (initial == null) "Save transaction" else "Update transaction") }
            TextButton(onClick = onDismiss, modifier = Modifier.fillMaxWidth()) { Text("Cancel") }
        }
    }
}

@Composable
private fun EmptyPanel(title: String, message: String, action: String, onAction: () -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(21.dp),
        color = MaterialTheme.colorScheme.surface,
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(Modifier.fillMaxWidth().padding(19.dp), horizontalAlignment = Alignment.Start) {
            Box(Modifier.size(40.dp).clip(RoundedCornerShape(13.dp)).background(MaterialTheme.colorScheme.surfaceVariant), contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            }
            Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 11.dp))
            Text(message, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp))
            TextButton(onClick = onAction, contentPadding = PaddingValues(start = 0.dp, top = 7.dp, end = 8.dp, bottom = 0.dp)) { Text(action) }
        }
    }
}

private fun monthTitle(offset: Int): String {
    val calendar = Calendar.getInstance().apply {
        set(Calendar.DAY_OF_MONTH, 1)
        add(Calendar.MONTH, offset)
    }
    return SimpleDateFormat("MMMM yyyy", Locale.getDefault()).format(calendar.time)
}

private fun sameCalendarDay(first: Long, second: Long): Boolean {
    val a = Calendar.getInstance().apply { timeInMillis = first }
    val b = Calendar.getInstance().apply { timeInMillis = second }
    return a.get(Calendar.YEAR) == b.get(Calendar.YEAR) && a.get(Calendar.DAY_OF_YEAR) == b.get(Calendar.DAY_OF_YEAR)
}

private fun matchesPeriod(time: Long, period: String): Boolean = when (period) {
    "This month" -> isInMonth(time, 0)
    "Last month" -> isInMonth(time, -1)
    else -> true
}

internal fun transactionsToCsv(items: List<WalletTransaction>): String {
    fun cell(value: String) = "\"" + value.replace("\"", "\"\"") + "\""
    return buildString {
        appendLine("id,title,amount_inr,category,type,payment_method,date_millis,note")
        items.forEach { item ->
            val rupees = java.math.BigDecimal.valueOf(item.amountPaise, 2).toPlainString()
            appendLine(listOf(item.id.toString(), cell(item.title), rupees, cell(item.category), cell(item.type), cell(item.paymentMethod), item.dateMillis.toString(), cell(item.note)).joinToString(","))
        }
    }
}

internal fun createBackup(items: List<WalletTransaction>, budgets: List<CategoryBudget>): String {
    val root = JSONObject().put("format", "wallet-backup").put("version", 2)
    val txArray = JSONArray()
    items.forEach { item ->
        txArray.put(JSONObject()
            .put("id", item.id)
            .put("title", item.title)
            .put("amountPaise", item.amountPaise)
            .put("category", item.category)
            .put("type", item.type)
            .put("paymentMethod", item.paymentMethod)
            .put("dateMillis", item.dateMillis)
            .put("note", item.note)
            .put("updatedAtMillis", item.updatedAtMillis))
    }
    val budgetArray = JSONArray()
    budgets.forEach { budget ->
        budgetArray.put(JSONObject().put("category", budget.category).put("monthKey", budget.monthKey).put("limitPaise", budget.limitPaise))
    }
    root.put("transactions", txArray).put("budgets", budgetArray)
    return root.toString(2)
}

internal fun parseBackup(json: String): Pair<List<WalletTransaction>, List<CategoryBudget>> {
    val root = JSONObject(json)
    require(root.optString("format") == "wallet-backup") { "Not a Wallet backup" }
    val version = root.optInt("version")
    require(version == 1 || version == 2) { "Unsupported backup version" }
    val txArray = root.getJSONArray("transactions")
    require(txArray.length() <= 100_000) { "Backup contains too many transactions" }
    val transactions = (0 until txArray.length()).map { index ->
        val item = txArray.getJSONObject(index)
        WalletTransaction(
            id = item.optLong("id", 0),
            title = item.getString("title"),
            amountPaise = item.getLong("amountPaise"),
            category = item.getString("category"),
            type = item.getString("type"),
            paymentMethod = item.getString("paymentMethod"),
            dateMillis = item.optLong("dateMillis", 0),
            note = item.optString("note", ""),
            updatedAtMillis = item.optLong("updatedAtMillis", 0)
        )
    }
    val budgetArray = root.optJSONArray("budgets") ?: JSONArray()
    require(budgetArray.length() <= 1_000) { "Backup contains too many budgets" }
    val budgets = (0 until budgetArray.length()).map { index ->
        val item = budgetArray.getJSONObject(index)
        CategoryBudget(
            category = item.getString("category"),
            monthKey = if (version >= 2) item.getString("monthKey") else monthKey(),
            limitPaise = item.getLong("limitPaise")
        )
    }
    require(transactions.all {
        it.id >= 0 && it.amountPaise > 0 && it.title.isNotBlank() && it.title.length <= 200 &&
            it.category.isNotBlank() && it.category.length <= 80 && it.type in setOf("Expense", "Income") &&
            it.paymentMethod in setOf("UPI", "Cash") && it.dateMillis > 0 && it.note.length <= 500
    }) { "Backup contains an invalid transaction" }
    require(budgets.all {
        it.category.isNotBlank() && it.category.length <= 80 && it.limitPaise > 0 &&
            it.monthKey.matches(Regex("""\d{4}-(0[1-9]|1[0-2])"""))
    }) { "Backup contains an invalid budget" }
    require(budgets.map { it.category.lowercase() to it.monthKey }.distinct().size == budgets.size) {
        "Backup contains duplicate category budgets for a month"
    }
    return transactions to budgets
}
