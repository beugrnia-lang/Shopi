package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import com.example.model.CartItem
import com.example.model.PaymentMethod
import com.example.security.SavedBuyerContact
import com.example.util.QrAndReceiptUtils

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CartCheckoutSheet(
    cartItems: List<CartItem>,
    savedContact: SavedBuyerContact,
    defaultUserName: String,
    isSubmitting: Boolean,
    checkoutError: String?,
    onUpdateQuantity: (String, Int) -> Unit,
    onRemoveItem: (String) -> Unit,
    onSubmitOrder: (
        buyerName: String,
        whatsappNumber: String,
        paymentMethod: PaymentMethod,
        paymentProofRef: String,
        proofDigest: String
    ) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var buyerName by remember { mutableStateOf(savedContact.buyerName.ifBlank { defaultUserName }) }
    var whatsappNumber by remember { mutableStateOf(savedContact.whatsappNumber) }
    var selectedMethod by remember { mutableStateOf(PaymentMethod.QRIS) }
    var paymentProofRef by remember { mutableStateOf("") }
    var proofImageUri by remember { mutableStateOf<Uri?>(null) }

    LaunchedEffect(savedContact) {
        if (buyerName.isBlank() && savedContact.buyerName.isNotBlank()) {
            buyerName = savedContact.buyerName
        }
        if (whatsappNumber.isBlank() && savedContact.whatsappNumber.isNotBlank()) {
            whatsappNumber = savedContact.whatsappNumber
        }
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            proofImageUri = uri
            if (paymentProofRef.isBlank()) {
                paymentProofRef = "${selectedMethod.name}-IMG-${System.currentTimeMillis().toString().takeLast(6)}"
            }
        }
    }

    val totalAmount = remember(cartItems) { cartItems.sumOf { it.product.price * it.quantity } }
    val qrisSessionRef = remember(totalAmount) { "SARIF${totalAmount}${(System.currentTimeMillis() % 10000)}" }
    val qrisBitmap = remember(totalAmount, selectedMethod) {
        val payload = QrAndReceiptUtils.buildQrisPayload(totalAmount.coerceAtLeast(1000L), qrisSessionRef)
        QrAndReceiptUtils.generateQrBitmap(payload, 440)
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = "Keranjang & Pembayaran Digital",
                style = MaterialTheme.typography.headlineMedium
            )

            if (cartItems.isEmpty()) {
                Text(
                    text = "Keranjang belanja kosong.",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 24.dp)
                )
            } else {
                // Cart Item List
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        cartItems.forEach { item ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(item.product.name, style = MaterialTheme.typography.titleMedium)
                                    Text(
                                        text = "${QrAndReceiptUtils.formatRupiah(item.product.price)} / item",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    IconButton(onClick = { onUpdateQuantity(item.product.id, -1) }) {
                                        Icon(Icons.Default.Remove, contentDescription = "Kurangi jumlah")
                                    }
                                    Text(
                                        text = item.quantity.toString(),
                                        style = MaterialTheme.typography.titleMedium,
                                        modifier = Modifier.padding(horizontal = 4.dp)
                                    )
                                    IconButton(onClick = { onUpdateQuantity(item.product.id, 1) }) {
                                        Icon(Icons.Default.Add, contentDescription = "Tambah jumlah")
                                    }
                                    IconButton(onClick = { onRemoveItem(item.product.id) }) {
                                        Icon(
                                            Icons.Default.Delete,
                                            contentDescription = "Hapus item",
                                            tint = MaterialTheme.colorScheme.error
                                        )
                                    }
                                }
                            }
                        }
                        HorizontalDivider()
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Total Bayar", style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = QrAndReceiptUtils.formatRupiah(totalAmount),
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                // Buyer Contact Inputs
                OutlinedTextField(
                    value = buyerName,
                    onValueChange = { buyerName = it },
                    label = { Text("Nama Pembeli") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("checkout_buyer_name")
                )

                OutlinedTextField(
                    value = whatsappNumber,
                    onValueChange = { whatsappNumber = it },
                    label = { Text("Nomor WhatsApp Pembeli") },
                    placeholder = { Text("Contoh: 082382023020") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("checkout_whatsapp")
                )

                // Digital Payment Method Selector (ONLY DANA, GoPay, QRIS)
                Text(
                    text = "Pilih Uang Digital (Hanya DANA / GoPay / QRIS)",
                    style = MaterialTheme.typography.titleMedium
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    PaymentMethod.entries.forEach { method ->
                        FilterChip(
                            selected = selectedMethod == method,
                            onClick = { selectedMethod = method },
                            label = { Text(method.label) },
                            leadingIcon = if (selectedMethod == method) {
                                { Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp)) }
                            } else null,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("pay_method_${method.name.lowercase()}")
                        )
                    }
                }

                // Live QRIS & 082382023020 Account Box
                Card(
                    colors = CardDefaults.cardColors(containerColor = Color(0xFF0F172A)),
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(Icons.Default.QrCode2, contentDescription = null, tint = Color(0xFF10B981))
                            Text(
                                text = "SCAN QRIS / TRANSFER ${selectedMethod.label}",
                                style = MaterialTheme.typography.titleMedium,
                                color = Color.White
                            )
                        }
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(14.dp))
                                .background(Color.White)
                                .border(2.dp, Color(0xFF10B981), RoundedCornerShape(14.dp))
                                .padding(10.dp)
                        ) {
                            Image(
                                bitmap = qrisBitmap.asImageBitmap(),
                                contentDescription = "QRIS Pembayaran Shop Arif",
                                modifier = Modifier.size(180.dp)
                            )
                        }
                        Text(
                            text = "Rekening / E-Wallet Tujuan: ${QrAndReceiptUtils.ADMIN_DISPLAY_NUMBER}",
                            style = MaterialTheme.typography.titleMedium,
                            color = Color(0xFF34D399)
                        )
                        Text(
                            text = "a.n. SHOP ARIF DIGITAL • Nominal ${QrAndReceiptUtils.formatRupiah(totalAmount)}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color(0xFFCBD5E1)
                        )
                        OutlinedButton(
                            onClick = {
                                QrAndReceiptUtils.copyToClipboard(
                                    context,
                                    "Nomor ${selectedMethod.label}",
                                    QrAndReceiptUtils.ADMIN_DISPLAY_NUMBER
                                )
                            }
                        ) {
                            Icon(Icons.Default.ContentCopy, contentDescription = "Salin nomor", tint = Color(0xFF34D399))
                            Spacer(Modifier.width(6.dp))
                            Text("Salin Nomor 082382023020", color = Color.White)
                        }
                    }
                }

                // Payment Proof & Anti-Fraud Validation
                OutlinedTextField(
                    value = paymentProofRef,
                    onValueChange = { paymentProofRef = it },
                    label = { Text("Nomor Referensi / Bukti Transfer") },
                    placeholder = { Text("Masukkan ID Transaksi DANA/GoPay/QRIS") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("checkout_proof_ref")
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            photoPickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.PhotoLibrary, contentDescription = "Pilih screenshot bukti")
                        Spacer(Modifier.width(6.dp))
                        Text(if (proofImageUri == null) "Lampirkan Foto Bukti" else "Bukti Terlampir ✓")
                    }
                }

                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            Icons.Default.Lock,
                            contentDescription = "Keamanan Anti-Fraud",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "Data dienkripsi AES-256-GCM. Struk palsu atau duplikat otomatis ditolak dan akun akan dibanned permanen.",
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }

                if (checkoutError != null) {
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = checkoutError,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }

                Button(
                    onClick = {
                        onSubmitOrder(
                            buyerName,
                            whatsappNumber,
                            selectedMethod,
                            paymentProofRef,
                            proofImageUri?.toString().orEmpty()
                        )
                    },
                    enabled = !isSubmitting,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp)
                        .testTag("submit_order_button")
                ) {
                    if (isSubmitting) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(22.dp),
                            color = MaterialTheme.colorScheme.onPrimary,
                            strokeWidth = 2.dp
                        )
                        Spacer(Modifier.width(8.dp))
                        Text("Memvalidasi & Mengenkripsi...")
                    } else {
                        Text("Konfirmasi & Buat Struk Pembelian", fontWeight = FontWeight.Bold)
                    }
                }

                Spacer(Modifier.height(24.dp))
            }
        }
    }
}
