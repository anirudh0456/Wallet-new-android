package com.wallet.expensetracker

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import androidx.lifecycle.viewmodel.compose.viewModel
import com.wallet.expensetracker.data.*
import com.wallet.expensetracker.ui.*

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { WalletApp() }
    }
}

private val Blue = androidx.compose.ui.graphics.Color(0xFF4778D5)
private val Mint = androidx.compose.ui.graphics.Color(0xFF7DDCC2)

@Composable
fun WalletApp(vm: WalletViewModel = viewModel()) {
    var dark by remember { mutableStateOf(false) }
    val scheme = if (dark) darkColorScheme(primary=androidx.compose.ui.graphics.Color(0xFF9DBBFF), surface=androidx.compose.ui.graphics.Color(0xFF171B24), background=androidx.compose.ui.graphics.Color(0xFF10141C))
        else lightColorScheme(primary=Blue, surface=androidx.compose.ui.graphics.Color(0xFFFDFEFF), background=androidx.compose.ui.graphics.Color(0xFFF3F6FB))
    MaterialTheme(colorScheme=scheme) {
        val tx by vm.transactions.collectAsState()
        val budgets by vm.budgets.collectAsState()
        var tab by remember { mutableStateOf("Home") }
        var showAdd by remember { mutableStateOf(false) }
        var showSettings by remember { mutableStateOf(false) }
        var showProfile by remember { mutableStateOf(false) }
        val totalExpense = tx.filter { it.type == "Expense" }.sumOf { it.amountPaise }
        val totalIncome = tx.filter { it.type == "Income" }.sumOf { it.amountPaise }
        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            bottomBar = {
                NavigationBar(containerColor=MaterialTheme.colorScheme.surface.copy(alpha=.94f), tonalElevation=0.dp) {
                    listOf("Home","Activity","Add","Budget","Insights").forEach { item ->
                        NavigationBarItem(selected=tab==item, onClick={ if(item=="Add") showAdd=true else tab=item },
                            icon={ Icon(when(item) { "Home"->Icons.Rounded.Home; "Activity"->Icons.Rounded.ReceiptLong; "Add"->Icons.Rounded.AddCircle; "Budget"->Icons.Rounded.PieChart; else->Icons.Rounded.Insights }, null) },
                            label={ Text(item) })
                    }
                }
            }
        ) { padding ->
            Column(Modifier.fillMaxSize().padding(padding).padding(horizontal=18.dp)) {
                Row(Modifier.fillMaxWidth().padding(top=18.dp,bottom=14.dp), horizontalArrangement=Arrangement.SpaceBetween, verticalAlignment=Alignment.CenterVertically) {
                    Column {
                        Text("WALLET", style=MaterialTheme.typography.labelMedium, color=Blue, fontWeight=FontWeight.Bold, letterSpacing=2.sp)
                        Text(if(showSettings) "Settings" else if(showProfile) "Profile" else tab, style=MaterialTheme.typography.headlineMedium, fontWeight=FontWeight.Bold)
                    }
                    Row {
                        IconButton(onClick={ showProfile=!showProfile; showSettings=false }) { Icon(Icons.Rounded.AccountCircle, "Profile") }
                        IconButton(onClick={ showSettings=!showSettings; showProfile=false }) { Icon(Icons.Rounded.Settings, "Settings") }
                    }
                }
                when {
                    showSettings -> {
                        Text("Appearance", fontWeight=FontWeight.SemiBold)
                        Row(verticalAlignment=Alignment.CenterVertically) { Text("Dark theme", Modifier.weight(1f)); Switch(dark,{dark=it}) }
                        Text("Your data stays on this device. No bank connection or payment processing.", color=MaterialTheme.colorScheme.onSurfaceVariant)
                        OutlinedButton(onClick={showSettings=false}) { Text("Done") }
                    }
                    showProfile -> {
                        Card(shape=RoundedCornerShape(26.dp), modifier=Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(20.dp)) {
                                Icon(Icons.Rounded.AccountCircle, null, Modifier.size(48.dp), tint=Blue)
                                Text("Local Wallet", style=MaterialTheme.typography.titleLarge, fontWeight=FontWeight.Bold)
                                Text("No account or cloud sign-in is configured.")
                            }
                        }
                    }
                    tab=="Home" -> {
                        BalanceCard(totalIncome-totalExpense)
                        Row(Modifier.fillMaxWidth().padding(top=18.dp), horizontalArrangement=Arrangement.spacedBy(12.dp)) {
                            MetricCard("Income", totalIncome, Modifier.weight(1f), Mint)
                            MetricCard("Expenses", totalExpense, Modifier.weight(1f), androidx.compose.ui.graphics.Color(0xFFFFA8A8))
                        }
                        SectionTitle("Recent transactions")
                        TransactionList(tx.take(5), vm)
                    }
                    tab=="Activity" -> {
                        SectionTitle("All transactions")
                        var filter by remember { mutableStateOf("All") }
                        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                            listOf("All","Expense","Income").forEachIndexed { i, f ->
                                SegmentedButton(selected=filter==f,onClick={filter=f},shape=SegmentedButtonDefaults.itemShape(i,3)) { Text(f) }
                            }
                        }
                        TransactionList(if(filter=="All") tx else tx.filter { it.type==filter }, vm)
                    }
                    tab=="Budget" -> {
                        var category by remember { mutableStateOf("Food") }
                        var amount by remember { mutableStateOf("") }
                        Card(shape=RoundedCornerShape(24.dp), modifier=Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(16.dp), verticalArrangement=Arrangement.spacedBy(10.dp)) {
                                Text("Set category budget", fontWeight=FontWeight.Bold)
                                OutlinedTextField(category,{category=it},label={Text("Category")},singleLine=true)
                                OutlinedTextField(amount,{amount=it},label={Text("Monthly limit (₹)")},singleLine=true)
                                Button(onClick={vm.budget(category,amount);amount=""}, modifier=Modifier.fillMaxWidth()) { Text("Save budget") }
                            }
                        }
                        budgets.forEach { b ->
                            val spent = tx.filter { it.type=="Expense" && it.category==b.category }.sumOf { it.amountPaise }
                            Card(Modifier.fillMaxWidth().padding(top=10.dp), shape=RoundedCornerShape(20.dp)) {
                                Column(Modifier.padding(16.dp)) {
                                    Row(verticalAlignment=Alignment.CenterVertically) { Text(b.category,Modifier.weight(1f),fontWeight=FontWeight.Bold); Text("${formatRupees(spent)} / ${formatRupees(b.limitPaise)}") }
                                    LinearProgressIndicator(progress={ (spent.toFloat()/b.limitPaise).coerceIn(0f,1f) }, modifier=Modifier.fillMaxWidth().padding(vertical=10.dp))
                                    Text(if(spent>=b.limitPaise) "Budget exceeded" else if(spent>=b.limitPaise*.8) "Near your limit" else "On track", color=MaterialTheme.colorScheme.onSurfaceVariant)
                                    TextButton(onClick={vm.removeBudget(b.category)}) { Text("Remove") }
                                }
                            }
                        }
                    }
                    else -> {
                        Card(shape=RoundedCornerShape(26.dp), modifier=Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(20.dp)) {
                                Text("Spending overview", style=MaterialTheme.typography.titleLarge, fontWeight=FontWeight.Bold)
                                Text("Total income: ${formatRupees(totalIncome)}")
                                Text("Total expenses: ${formatRupees(totalExpense)}")
                                Text("Net balance: ${formatRupees(totalIncome-totalExpense)}")
                            }
                        }
                        SectionTitle("By category")
                        tx.filter { it.type=="Expense" }.groupBy { it.category }.forEach { (cat, rows) ->
                            Row(Modifier.fillMaxWidth().padding(vertical=8.dp), horizontalArrangement=Arrangement.SpaceBetween) { Text(cat); Text(formatRupees(rows.sumOf { it.amountPaise }), fontWeight=FontWeight.SemiBold) }
                        }
                    }
                }
            }
            if(showAdd) AddTransactionDialog(onDismiss={showAdd=false}, onSave={t,a,c,ty,m,n -> vm.add(t,a,c,ty,m,n); showAdd=false})
        }
    }
}

@Composable private fun BalanceCard(balance: Long) {
    Card(shape=RoundedCornerShape(28.dp), modifier=Modifier.fillMaxWidth().height(172.dp)) {
        Box(Modifier.fillMaxSize().background(Brush.linearGradient(listOf(androidx.compose.ui.graphics.Color(0xFF243D67), androidx.compose.ui.graphics.Color(0xFF527ED0)))).padding(22.dp)) {
            Column {
                Text("TOTAL BALANCE", color=androidx.compose.ui.graphics.Color.White.copy(alpha=.75f), letterSpacing=1.5.sp)
                Text(formatRupees(balance), color=androidx.compose.ui.graphics.Color.White, style=MaterialTheme.typography.headlineLarge, fontWeight=FontWeight.Bold)
                Spacer(Modifier.height(14.dp))
                Text("Your money, clearly.", color=androidx.compose.ui.graphics.Color.White.copy(alpha=.8f))
            }
        }
    }
}
@Composable private fun MetricCard(label: String, amount: Long, modifier: Modifier, tint: androidx.compose.ui.graphics.Color) {
    Card(modifier, shape=RoundedCornerShape(22.dp)) { Column(Modifier.padding(15.dp)) {
        Box(Modifier.size(9.dp).clip(CircleShape).background(tint))
        Text(label, color=MaterialTheme.colorScheme.onSurfaceVariant, modifier=Modifier.padding(top=8.dp))
        Text(formatRupees(amount), fontWeight=FontWeight.Bold, style=MaterialTheme.typography.titleMedium)
    } }
}
@Composable private fun SectionTitle(text: String) { Text(text, style=MaterialTheme.typography.titleLarge, fontWeight=FontWeight.Bold, modifier=Modifier.padding(top=20.dp,bottom=10.dp)) }

@Composable private fun TransactionList(items: List<WalletTransaction>, vm: WalletViewModel) {
    if(items.isEmpty()) {
        Box(Modifier.fillMaxWidth().padding(30.dp), contentAlignment=Alignment.Center) { Text("No transactions yet. Tap Add to get started.", color=MaterialTheme.colorScheme.onSurfaceVariant) }
    } else LazyColumn(verticalArrangement=Arrangement.spacedBy(8.dp)) {
        items(items, key={it.id}) { item ->
            Card(shape=RoundedCornerShape(18.dp), modifier=Modifier.fillMaxWidth()) {
                Row(Modifier.padding(14.dp), verticalAlignment=Alignment.CenterVertically) {
                    Box(Modifier.size(42.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary.copy(alpha=.12f)), contentAlignment=Alignment.Center) { Icon(if(item.type=="Income") Icons.Rounded.ArrowDownward else Icons.Rounded.ArrowUpward, null, tint=MaterialTheme.colorScheme.primary) }
                    Column(Modifier.weight(1f).padding(start=12.dp)) {
                        Text(item.title, fontWeight=FontWeight.SemiBold)
                        Text("${item.category} • ${item.paymentMethod}", style=MaterialTheme.typography.bodySmall, color=MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Column(horizontalAlignment=Alignment.End) {
                        Text((if(item.type=="Income") "+" else "−")+formatRupees(item.amountPaise), fontWeight=FontWeight.Bold)
                        TextButton(onClick={vm.delete(item)}) { Text("Delete") }
                    }
                }
            }
        }
    }
}
@Composable private fun AddTransactionDialog(onDismiss:()->Unit, onSave:(String,String,String,String,String,String)->Unit) {
    var title by remember { mutableStateOf("") }; var amount by remember { mutableStateOf("") }
    var category by remember { mutableStateOf("Food") }; var type by remember { mutableStateOf("Expense") }
    var method by remember { mutableStateOf("UPI") }; var note by remember { mutableStateOf("") }
    AlertDialog(onDismissRequest=onDismiss, title={Text("New transaction")}, text={
        Column(verticalArrangement=Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(title,{title=it},label={Text("Title")},singleLine=true)
            OutlinedTextField(amount,{amount=it},label={Text("Amount (₹)")},singleLine=true)
            OutlinedTextField(category,{category=it},label={Text("Category")},singleLine=true)
            Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                FilterChip(selected=type=="Expense",onClick={type="Expense"},label={Text("Expense")})
                FilterChip(selected=type=="Income",onClick={type="Income"},label={Text("Income")})
            }
            Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                FilterChip(selected=method=="UPI",onClick={method="UPI"},label={Text("UPI")})
                FilterChip(selected=method=="Cash",onClick={method="Cash"},label={Text("Cash")})
            }
            OutlinedTextField(note,{note=it},label={Text("Note (optional)")},singleLine=true)
        }
    }, confirmButton={ Button(onClick={onSave(title,amount,category,type,method,note)},enabled=title.isNotBlank() && amount.toPaiseOrNull()!=null) { Text("Save") } }, dismissButton={TextButton(onClick=onDismiss){Text("Cancel")}})
}
