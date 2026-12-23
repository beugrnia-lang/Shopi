package com.example.ui.screens

import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ConfirmationNumber
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.HourglassTop
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.model.Order
import com.example.model.OrderStatus
import com.example.model.UiState
import com.example.util.QrAndReceiptUtils

@Composable
fun OrdersScreen(
    ordersState: UiState<List<Order>>,
    onOpenTicketScanner: () -> Unit,
    modifier: Modifier = Modifier
) {
    var selectedReceiptOrder by remember { mutableStateOf<Order?>(null) }
    var selectedTicketOrder by remember { mutableStateOf<Order?>(null) }

    Column(modifier = modifier.fillMaxSize()) {
        when (ordersState) {
            is UiState.Loading -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            }
            is UiState.Error -> {
                Box(modifier = Modifier.fillMaxSize().padding(16.dp), contentAlignment = Alignment.Center) {
                    Text(ordersState.message, color = MaterialTheme.colorScheme.error)
                }
            }
            is UiState.Success -> {
                val orders = ordersState.data
                if (orders.isEmpty()) {
                    Box(modifier = Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                Icons.Default.ReceiptLong,
                                contentDescription = null,
                                modifier = Modifier.size(48.dp),
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Text("Belum ada pesanan", style = MaterialTheme.typography.titleLarge)
                            Text(
                                text = "Pilih APK atau Tiket Konser di Toko, lalu bayar via DANA, GoPay, atau QRIS.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        item {
                            Text(
                                text = "Pesanan & Struk Digital",
                                style = MaterialTheme.typography.headlineMedium
                            )
                        }
                        items(orders, key = { it.id }) { order ->
                            OrderCard(
                                order = order,
                                onViewReceipt = { selectedReceiptOrder = order },
                                onViewTicket = { selectedTicketOrder = order },
                                onOpenScanner = onOpenTicketScanner
                            )
                        }
                    }
                }
            }
        }
    }

    selectedReceiptOrder?.let { order ->
        ReceiptDialog(order = order, onDismiss = { selectedReceiptOrder = null })
    }

    selectedTicketOrder?.let { order ->
        TicketBarcodeDialog(
            order = order,
            onOpenScanner = {
                selectedTicketOrder = null
                onOpenTicketScanner()
            },
            onDismiss = { selectedTicketOrder = null }
        )
    }
}

@Composable
private fun OrderCard(
    order: Order,
    onViewReceipt: () -> Unit,
    onViewTicket: () -> Unit,
    onOpenScanner: () -> Unit
) {
    val context = LocalContext.current
    val statusColor = when (order.statusEnum) {
        OrderStatus.APPROVED -> Color(0xFF059669)
        OrderStatus.PENDING -> Color(0xFFD97706)
        OrderStatus.REJECTED, OrderStatus.BANNED_FRAUD -> Color(0xFFDC2626)
    }

    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("order_card_${order.receiptCode}")
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = order.receiptCode,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
                Surface(
                    color = statusColor.copy(alpha = 0.14f),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = when (order.statusEnum) {
                                OrderStatus.APPROVED -> Icons.Default.CheckCircle
                                OrderStatus.PENDING -> Icons.Default.HourglassTop
                                else -> Icons.Default.Block
                            },
                            contentDescription = null,
                            tint = statusColor,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = order.statusEnum.label,
                            style = MaterialTheme.typography.labelMedium,
                            color = statusColor,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            Text(text = order.itemsSummary, style = MaterialTheme.typography.titleMedium)
            Text(
                text = "${order.paymentMethodEnum.label} • ${QrAndReceiptUtils.formatRupiah(order.totalAmount)} • Ref: ${order.paymentProofRef}",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = QrAndReceiptUtils.formatDateTime(order.createdAt?.toDate()?.time),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (!order.adminNote.isNullOrBlank()) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Catatan Admin: ${order.adminNote}",
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }

            // Unlocked APK Downloads once Approved
            if (order.statusEnum == OrderStatus.APPROVED && !order.unlockedApkUrls.isNullOrEmpty()) {
                Surface(
                    color = Color(0xFF059669).copy(alpha = 0.10f),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "APK Resmi Terbuka & Siap Download",
                            style = MaterialTheme.typography.titleMedium,
                            color = Color(0xFF059669)
                        )
                        order.unlockedApkUrls.forEach { entry ->
                            val label = entry.substringBefore("|")
                            Button(
                                onClick = { QrAndReceiptUtils.downloadOrShareApkPackage(context, order, entry) },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("download_apk_${order.receiptCode}")
                            ) {
                                Icon(Icons.Default.Download, contentDescription = "Download APK")
                                Spacer(Modifier.width(8.dp))
                                Text("Download $label")
                            }
                        }
                    }
                }
            }

            // Unlocked Concert Ticket Barcode once Approved
            if (order.statusEnum == OrderStatus.APPROVED && !order.concertTicketCode.isNullOrBlank()) {
                Surface(
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.5f),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "E-Ticket Konser Aktif",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                            Text(
                                text = if (order.ticketRedeemed) "Sudah Check-In" else "Siap Scan",
                                style = MaterialTheme.typography.labelMedium,
                                color = if (order.ticketRedeemed) Color(0xFFD97706) else Color(0xFF059669),
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = onViewTicket,
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Default.ConfirmationNumber, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Lihat Barcode")
                            }
                            OutlinedButton(
                                onClick = onOpenScanner,
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Default.QrCodeScanner, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Scan Tiket")
                            }
                        }
                    }
                }
            }

            HorizontalDivider()

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onViewReceipt,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Default.ReceiptLong, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Struk")
                }
                Button(
                    onClick = { QrAndReceiptUtils.openWhatsAppOrder(context, order) },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF16A34A)),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("WhatsApp")
                }
                OutlinedButton(
                    onClick = { QrAndReceiptUtils.openTelegramOrder(context, order) },
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Telegram")
                }
            }
        }
    }
}

@Composable
fun ReceiptDialog(order: Order, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val qrBitmap = remember(order.receiptCode, order.receiptHash) {
        QrAndReceiptUtils.generateQrBitmap(
            "SHOPARIF|${order.receiptCode}|${order.totalAmount}|${order.receiptHash.take(16)}",
            360
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Default.ReceiptLong, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Text("Struk ${order.receiptCode}")
            }
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color.White)
                        .padding(8.dp)
                ) {
                    Image(
                        bitmap = qrBitmap.asImageBitmap(),
                        contentDescription = "QR Verifikasi Struk",
                        modifier = Modifier.size(140.dp)
                    )
                }
                ReceiptRow("Pembeli", order.buyerName)
                ReceiptRow("WhatsApp", order.whatsappNumber)
                ReceiptRow("Produk", order.itemsSummary)
                ReceiptRow("Metode", "${order.paymentMethodEnum.label} (${order.paymentTargetAccount})")
                ReceiptRow("Bukti Ref", order.paymentProofRef)
                ReceiptRow("Total", QrAndReceiptUtils.formatRupiah(order.totalAmount))
                ReceiptRow("Status", order.statusEnum.label)
                ReceiptRow("Hash SHA-256", order.receiptHash.take(20))

                Spacer(Modifier.height(4.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = { QrAndReceiptUtils.openWhatsAppOrder(context, order) },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF16A34A)),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("WA 082382023020")
                    }
                    OutlinedButton(
                        onClick = { QrAndReceiptUtils.openTelegramOrder(context, order) },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Telegram")
                    }
                }
                OutlinedButton(
                    onClick = {
                        QrAndReceiptUtils.generateAndShareReceiptImage(context, order)
                            .onFailure {
                                Toast.makeText(context, "Gagal membuat PNG struk", Toast.LENGTH_SHORT).show()
                            }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.Download, contentDescription = "Unduh struk PNG")
                    Spacer(Modifier.width(6.dp))
                    Text("Download / Bagikan Struk PNG")
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Selesai") }
        }
    )
}

@Composable
private fun ReceiptRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.width(12.dp))
        Text(value, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun TicketBarcodeDialog(
    order: Order,
    onOpenScanner: () -> Unit,
    onDismiss: () -> Unit
) {
    val ticketCode = order.concertTicketCode.orEmpty()
    val qrBitmap = remember(ticketCode) { QrAndReceiptUtils.generateQrBitmap(ticketCode, 380) }
    val code128Bitmap = remember(ticketCode) { QrAndReceiptUtils.generateBarcodeBitmap(ticketCode, 560, 150) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("E-Ticket Konser Shop Arif") },
        text = {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(order.itemsSummary, style = MaterialTheme.typography.titleMedium)
                Text("Atas nama: ${order.buyerName}", style = MaterialTheme.typography.bodyMedium)
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color.White)
                        .padding(8.dp)
                ) {
                    Image(
                        bitmap = qrBitmap.asImageBitmap(),
                        contentDescription = "QR Tiket Konser",
                        modifier = Modifier.size(160.dp)
                    )
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color.White)
                        .padding(6.dp)
                ) {
                    Image(
                        bitmap = code128Bitmap.asImageBitmap(),
                        contentDescription = "Barcode Code128 Tiket Konser",
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(64.dp)
                    )
                }
                Text(ticketCode, style = MaterialTheme.typography.labelSmall)
            }
        },
        confirmButton = {
            Button(onClick = onOpenScanner) {
                Text("Buka Scanner")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Tutup") }
        }
    )
}
