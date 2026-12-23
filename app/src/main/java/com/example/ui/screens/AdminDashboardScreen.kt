package com.example.ui.screens

import android.widget.Toast
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.example.model.Order
import com.example.model.OrderStatus
import com.example.model.Product
import com.example.model.ProductCategory
import com.example.model.UiState
import com.example.model.UserProfile
import com.example.ui.DateRangeFilter
import com.example.ui.FinancialSummary
import com.example.util.QrAndReceiptUtils

@Composable
fun AdminDashboardScreen(
    adminUnlocked: Boolean,
    adminAuthError: String?,
    productsState: UiState<List<Product>>,
    ordersState: UiState<List<Order>>,
    usersState: UiState<List<UserProfile>>,
    computeFinancialSummary: (List<Order>) -> FinancialSummary,
    onUnlockAdmin: (String) -> Unit,
    onLockAdmin: () -> Unit,
    onLoadSecretUrl: suspend (String) -> String,
    onSaveProduct: (
        existingId: String?, name: String, description: String, price: Long, stock: Long,
        category: ProductCategory, imageKey: String, imageUrl: String?, apkDownloadUrl: String?,
        eventDate: String?, eventVenue: String?, apkVersion: String?, active: Boolean, onDone: () -> Unit
    ) -> Unit,
    onDeleteProduct: (String) -> Unit,
    onApproveOrder: (Order, String) -> Unit,
    onRejectOrder: (Order, String) -> Unit,
    onBanFraudster: (Order, String) -> Unit,
    onToggleUserBan: (userId: String, banned: Boolean, reason: String) -> Unit,
    modifier: Modifier = Modifier
) {
    if (!adminUnlocked) {
        AdminPasscodeGate(
            authError = adminAuthError,
            onUnlock = onUnlockAdmin,
            modifier = modifier
        )
        return
    }

    var selectedTab by remember { mutableIntStateOf(0) }
    val tabs = listOf("Keuangan", "Transaksi", "Katalog", "Pengguna")

    Column(modifier = modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Default.AdminPanelSettings, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Text("Admin Shop Arif", style = MaterialTheme.typography.titleLarge)
            }
            OutlinedButton(onClick = onLockAdmin) {
                Icon(Icons.Default.Lock, contentDescription = "Kunci Admin", modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Kunci")
            }
        }

        PrimaryTabRow(selectedTabIndex = selectedTab) {
            tabs.forEachIndexed { index, title ->
                Tab(
                    selected = selectedTab == index,
                    onClick = { selectedTab = index },
                    text = { Text(title, maxLines = 1) }
                )
            }
        }

        when (selectedTab) {
            0 -> AdminFinanceTab(ordersState = ordersState, computeSummary = computeFinancialSummary)
            1 -> AdminTransactionsTab(
                ordersState = ordersState,
                onApprove = onApproveOrder,
                onReject = onRejectOrder,
                onBanFraudster = onBanFraudster
            )
            2 -> AdminCatalogTab(
                productsState = productsState,
                onLoadSecretUrl = onLoadSecretUrl,
                onSaveProduct = onSaveProduct,
                onDeleteProduct = onDeleteProduct
            )
            3 -> AdminUsersTab(
                usersState = usersState,
                onToggleUserBan = onToggleUserBan
            )
        }
    }
}

@Composable
private fun AdminPasscodeGate(
    authError: String?,
    onUnlock: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var passcode by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }

    Box(
        modifier = modifier
            .fillMaxSize()
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Card(
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            elevation = CardDefaults.cardElevation(defaultElevation = 4.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.size(60.dp)
                ) {
                    Icon(
                        Icons.Default.Lock,
                        contentDescription = "Akses Admin",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(14.dp)
                    )
                }
                Text("Login Khusus Admin", style = MaterialTheme.typography.headlineMedium)
                Text(
                    text = "Masukkan sandi rahasia Admin untuk mengelola katalog, verifikasi struk, laporan keuangan real-time, dan blokir penipu.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                OutlinedTextField(
                    value = passcode,
                    onValueChange = { passcode = it },
                    label = { Text("Sandi Admin") },
                    singleLine = true,
                    visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(onClick = { showPassword = !showPassword }) {
                            Icon(
                                if (showPassword) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                contentDescription = "Tampilkan sandi"
                            )
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("admin_passcode_input")
                )

                if (authError != null) {
                    Text(
                        text = authError,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodyMedium
                    )
                }

                Button(
                    onClick = { onUnlock(passcode) },
                    enabled = passcode.isNotBlank(),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("admin_unlock_button")
                ) {
                    Icon(Icons.Default.LockOpen, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Buka Dashboard Admin")
                }
            }
        }
    }
}

@Composable
private fun AdminFinanceTab(
    ordersState: UiState<List<Order>>,
    computeSummary: (List<Order>) -> FinancialSummary
) {
    when (ordersState) {
        is UiState.Loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        is UiState.Error -> Box(Modifier.fillMaxSize().padding(16.dp)) { Text(ordersState.message, color = MaterialTheme.colorScheme.error) }
        is UiState.Success -> {
            val summary = remember(ordersState.data) { computeSummary(ordersState.data) }
            LazyColumn(
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
                    Text("Laporan Keuangan Real-Time", style = MaterialTheme.typography.titleLarge)
                }
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = Color(0xFF0F172A)),
                        shape = RoundedCornerShape(20.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text("Total Pendapatan Disetujui", style = MaterialTheme.typography.labelLarge, color = Color(0xFF94A3B8))
                            Text(
                                text = QrAndReceiptUtils.formatRupiah(summary.approvedRevenue),
                                style = MaterialTheme.typography.displayLarge,
                                color = Color(0xFF10B981)
                            )
                            Text(
                                text = "24 Jam Terakhir: ${QrAndReceiptUtils.formatRupiah(summary.todayRevenue)} • Menunggu: ${QrAndReceiptUtils.formatRupiah(summary.pendingRevenue)}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = Color(0xFFE2E8F0)
                            )
                        }
                    }
                }
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        KpiSmallCard("Disetujui", "${summary.approvedCount}", Color(0xFF059669), Modifier.weight(1f))
                        KpiSmallCard("Pending", "${summary.pendingCount}", Color(0xFFD97706), Modifier.weight(1f))
                        KpiSmallCard("Ditolak/Ban", "${summary.rejectedOrFraudCount}", Color(0xFFDC2626), Modifier.weight(1f))
                    }
                }
                item {
                    Card(
                        shape = RoundedCornerShape(20.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text("Distribusi Pembayaran (Disetujui)", style = MaterialTheme.typography.titleMedium)
                            PaymentBreakdownChart(
                                dana = summary.danaRevenue,
                                gopay = summary.gopayRevenue,
                                qris = summary.qrisRevenue
                            )
                            Text(
                                text = "DANA: ${QrAndReceiptUtils.formatRupiah(summary.danaRevenue)} | GoPay: ${QrAndReceiptUtils.formatRupiah(summary.gopayRevenue)} | QRIS: ${QrAndReceiptUtils.formatRupiah(summary.qrisRevenue)}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun KpiSmallCard(title: String, value: String, accent: Color, modifier: Modifier = Modifier) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(title, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(value, style = MaterialTheme.typography.headlineMedium, color = accent, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun PaymentBreakdownChart(dana: Long, gopay: Long, qris: Long) {
    val maxVal = maxOf(dana, gopay, qris, 1L).toFloat()
    val bars = listOf(
        Triple("DANA", dana, Color(0xFF0EA5E9)),
        Triple("GoPay", gopay, Color(0xFF10B981)),
        Triple("QRIS", qris, Color(0xFF8B5CF6))
    )
    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(120.dp)
    ) {
        val barWidth = size.width / 5f
        val spacing = (size.width - barWidth * 3f) / 4f
        bars.forEachIndexed { idx, (_, value, color) ->
            val ratio = (value / maxVal).coerceIn(0.05f, 1f)
            val barH = size.height * ratio
            val x = spacing + idx * (barWidth + spacing)
            drawRoundRect(
                color = color,
                topLeft = Offset(x, size.height - barH),
                size = Size(barWidth, barH),
                cornerRadius = CornerRadius(14f, 14f)
            )
        }
    }
}

@Composable
private fun AdminTransactionsTab(
    ordersState: UiState<List<Order>>,
    onApprove: (Order, String) -> Unit,
    onReject: (Order, String) -> Unit,
    onBanFraudster: (Order, String) -> Unit
) {
    val context = LocalContext.current
    var statusFilter by remember { mutableStateOf<OrderStatus?>(null) }
    var dateFilter by remember { mutableStateOf(DateRangeFilter.ALL) }

    when (ordersState) {
        is UiState.Loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        is UiState.Error -> Box(Modifier.fillMaxSize().padding(16.dp)) { Text(ordersState.message, color = MaterialTheme.colorScheme.error) }
        is UiState.Success -> {
            val nowMs = System.currentTimeMillis()
            val filtered = ordersState.data.filter { order ->
                val matchesStatus = statusFilter == null || order.statusEnum == statusFilter
                val orderMs = order.createdAt?.toDate()?.time ?: nowMs
                val matchesDate = when (dateFilter) {
                    DateRangeFilter.ALL -> true
                    DateRangeFilter.TODAY -> nowMs - orderMs <= 24L * 60 * 60 * 1000L
                    DateRangeFilter.LAST_7_DAYS -> nowMs - orderMs <= 7L * 24L * 60 * 60 * 1000L
                    DateRangeFilter.LAST_30_DAYS -> nowMs - orderMs <= 30L * 24L * 60 * 60 * 1000L
                }
                matchesStatus && matchesDate
            }

            LazyColumn(
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        item {
                            FilterChip(
                                selected = statusFilter == null,
                                onClick = { statusFilter = null },
                                label = { Text("Semua (${ordersState.data.size})") }
                            )
                        }
                        items(OrderStatus.entries) { st ->
                            FilterChip(
                                selected = statusFilter == st,
                                onClick = { statusFilter = if (statusFilter == st) null else st },
                                label = { Text(st.label) }
                            )
                        }
                    }
                }
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        LazyRow(
                            modifier = Modifier.weight(1f),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            items(DateRangeFilter.entries) { range ->
                                FilterChip(
                                    selected = dateFilter == range,
                                    onClick = { dateFilter = range },
                                    label = { Text(range.label) }
                                )
                            }
                        }
                        Spacer(Modifier.width(8.dp))
                        Button(
                            onClick = {
                                QrAndReceiptUtils.exportOrdersToCsv(context, filtered)
                                    .onFailure {
                                        Toast.makeText(context, "Gagal ekspor CSV", Toast.LENGTH_SHORT).show()
                                    }
                            },
                            modifier = Modifier.testTag("export_csv_button")
                        ) {
                            Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("CSV")
                        }
                    }
                }

                items(filtered, key = { it.id }) { order ->
                    AdminOrderCard(
                        order = order,
                        onApprove = { onApprove(order, "Pembayaran DANA/GoPay/QRIS terkonfirmasi") },
                        onReject = { onReject(order, "Bukti pembayaran tidak sesuai") },
                        onBanFraudster = { onBanFraudster(order, "Struk pembayaran palsu / manipulatif") }
                    )
                }
            }
        }
    }
}

@Composable
private fun AdminOrderCard(
    order: Order,
    onApprove: () -> Unit,
    onReject: () -> Unit,
    onBanFraudster: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(order.receiptCode, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                Text(order.statusEnum.label, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
            }
            Text("${order.buyerName} (${order.whatsappNumber})", style = MaterialTheme.typography.titleMedium)
            Text(order.itemsSummary, style = MaterialTheme.typography.bodyMedium)
            Text(
                text = "${order.paymentMethodEnum.label} • ${QrAndReceiptUtils.formatRupiah(order.totalAmount)} • Ref: ${order.paymentProofRef}",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (order.statusEnum == OrderStatus.PENDING) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Button(
                        onClick = onApprove,
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF059669)),
                        modifier = Modifier.weight(1f).testTag("approve_order_${order.receiptCode}")
                    ) {
                        Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Setujui")
                    }
                    OutlinedButton(
                        onClick = onReject,
                        modifier = Modifier.weight(0.9f)
                    ) {
                        Icon(Icons.Default.Close, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Tolak")
                    }
                    Button(
                        onClick = onBanFraudster,
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                        modifier = Modifier.weight(0.9f)
                    ) {
                        Icon(Icons.Default.Block, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Ban")
                    }
                }
            }
        }
    }
}

@Composable
private fun AdminCatalogTab(
    productsState: UiState<List<Product>>,
    onLoadSecretUrl: suspend (String) -> String,
    onSaveProduct: (
        existingId: String?, name: String, description: String, price: Long, stock: Long,
        category: ProductCategory, imageKey: String, imageUrl: String?, apkDownloadUrl: String?,
        eventDate: String?, eventVenue: String?, apkVersion: String?, active: Boolean, onDone: () -> Unit
    ) -> Unit,
    onDeleteProduct: (String) -> Unit
) {
    var showEditor by remember { mutableStateOf(false) }
    var editingProduct by remember { mutableStateOf<Product?>(null) }

    when (productsState) {
        is UiState.Loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        is UiState.Error -> Box(Modifier.fillMaxSize().padding(16.dp)) { Text(productsState.message, color = MaterialTheme.colorScheme.error) }
        is UiState.Success -> {
            LazyColumn(
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
                    Button(
                        onClick = {
                            editingProduct = null
                            showEditor = true
                        },
                        modifier = Modifier.fillMaxWidth().testTag("admin_add_product_button")
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Tambah Produk Baru ke Katalog")
                    }
                }

                items(productsState.data, key = { it.id }) { product ->
                    Card(shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            ProductThumbnail(product = product, modifier = Modifier.size(64.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(product.name, style = MaterialTheme.typography.titleMedium)
                                Text(
                                    "${product.categoryEnum.label} • ${QrAndReceiptUtils.formatRupiah(product.price)} • Stok ${product.stock}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            IconButton(
                                onClick = {
                                    editingProduct = product
                                    showEditor = true
                                }
                            ) {
                                Icon(Icons.Default.Edit, contentDescription = "Edit produk")
                            }
                            IconButton(onClick = { onDeleteProduct(product.id) }) {
                                Icon(Icons.Default.Delete, contentDescription = "Hapus produk", tint = MaterialTheme.colorScheme.error)
                            }
                        }
                    }
                }
            }
        }
    }

    if (showEditor) {
        AdminProductEditorDialog(
            editingProduct = editingProduct,
            onLoadSecretUrl = onLoadSecretUrl,
            onSave = { id, name, desc, price, stock, cat, imgKey, imgUrl, apkUrl, evDate, evVenue, apkVer, active ->
                onSaveProduct(id, name, desc, price, stock, cat, imgKey, imgUrl, apkUrl, evDate, evVenue, apkVer, active) {
                    showEditor = false
                }
            },
            onDismiss = { showEditor = false }
        )
    }
}

@Composable
private fun AdminUsersTab(
    usersState: UiState<List<UserProfile>>,
    onToggleUserBan: (userId: String, banned: Boolean, reason: String) -> Unit
) {
    var userSearch by remember { mutableStateOf("") }
    var banTarget by remember { mutableStateOf<UserProfile?>(null) }
    var banReasonInput by remember { mutableStateOf("Mengirim struk pembayaran palsu") }

    when (usersState) {
        is UiState.Loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        is UiState.Error -> Box(Modifier.fillMaxSize().padding(16.dp)) { Text(usersState.message, color = MaterialTheme.colorScheme.error) }
        is UiState.Success -> {
            val filteredUsers = usersState.data.filter { user ->
                userSearch.isBlank() ||
                    user.displayName.contains(userSearch, ignoreCase = true) ||
                    user.email.contains(userSearch, ignoreCase = true) ||
                    user.whatsappNumber.contains(userSearch, ignoreCase = true)
            }

            LazyColumn(
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                item {
                    OutlinedTextField(
                        value = userSearch,
                        onValueChange = { userSearch = it },
                        placeholder = { Text("Cari nama, email, atau WA pembeli...") },
                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                items(filteredUsers, key = { it.userId }) { user ->
                    Card(shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(user.displayName, style = MaterialTheme.typography.titleMedium)
                                Text(user.email, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(
                                    "WA: ${user.whatsappNumber.ifBlank { "-" }} • Order: ${user.orderCount} • Strike: ${user.fraudStrikes}",
                                    style = MaterialTheme.typography.labelMedium
                                )
                                if (user.banned) {
                                    Text(
                                        "DIBLOKIR: ${user.banReason ?: "-"}",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.error
                                    )
                                }
                            }
                            if (user.banned) {
                                OutlinedButton(
                                    onClick = { onToggleUserBan(user.userId, false, "") }
                                ) {
                                    Text("Buka Ban")
                                }
                            } else {
                                Button(
                                    onClick = { banTarget = user },
                                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                                ) {
                                    Text("Ban")
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    banTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { banTarget = null },
            title = { Text("Blokir ${target.displayName}?") },
            text = {
                OutlinedTextField(
                    value = banReasonInput,
                    onValueChange = { banReasonInput = it },
                    label = { Text("Alasan Blokir") },
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    onClick = {
                        onToggleUserBan(target.userId, true, banReasonInput)
                        banTarget = null
                    }
                ) {
                    Text("Blokir Akun")
                }
            },
            dismissButton = {
                TextButton(onClick = { banTarget = null }) { Text("Batal") }
            }
        )
    }
}
