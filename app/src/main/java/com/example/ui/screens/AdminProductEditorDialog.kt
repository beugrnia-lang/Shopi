package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.model.Product
import com.example.model.ProductCategory

@Composable
fun AdminProductEditorDialog(
    editingProduct: Product?,
    onLoadSecretUrl: suspend (String) -> String,
    onSave: (
        existingId: String?,
        name: String,
        description: String,
        price: Long,
        stock: Long,
        category: ProductCategory,
        imageKey: String,
        imageUrl: String?,
        apkDownloadUrl: String?,
        eventDate: String?,
        eventVenue: String?,
        apkVersion: String?,
        active: Boolean
    ) -> Unit,
    onDismiss: () -> Unit
) {
    var name by remember(editingProduct) { mutableStateOf(editingProduct?.name.orEmpty()) }
    var description by remember(editingProduct) { mutableStateOf(editingProduct?.description.orEmpty()) }
    var priceText by remember(editingProduct) { mutableStateOf(editingProduct?.price?.toString().orEmpty()) }
    var stockText by remember(editingProduct) { mutableStateOf(editingProduct?.stock?.toString() ?: "10") }
    var category by remember(editingProduct) { mutableStateOf(editingProduct?.categoryEnum ?: ProductCategory.APK) }
    var imageKey by remember(editingProduct) { mutableStateOf(editingProduct?.imageKey ?: "apk_pro") }
    var imageUrl by remember(editingProduct) { mutableStateOf(editingProduct?.imageUrl.orEmpty()) }
    var apkDownloadUrl by remember(editingProduct) { mutableStateOf("") }
    var apkVersion by remember(editingProduct) { mutableStateOf(editingProduct?.apkVersion.orEmpty()) }
    var eventDate by remember(editingProduct) { mutableStateOf(editingProduct?.eventDate.orEmpty()) }
    var eventVenue by remember(editingProduct) { mutableStateOf(editingProduct?.eventVenue.orEmpty()) }
    var active by remember(editingProduct) { mutableStateOf(editingProduct?.active ?: true) }
    var formError by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(editingProduct?.id) {
        if (editingProduct != null) {
            apkDownloadUrl = onLoadSecretUrl(editingProduct.id)
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (editingProduct == null) "Tambah Produk Katalog" else "Edit Produk") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Nama Produk") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("admin_product_name")
                )
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("Deskripsi") },
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier.fillMaxWidth().testTag("admin_product_desc")
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = priceText,
                        onValueChange = { priceText = it.filter { c -> c.isDigit() } },
                        label = { Text("Harga (Rp)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f).testTag("admin_product_price")
                    )
                    OutlinedTextField(
                        value = stockText,
                        onValueChange = { stockText = it.filter { c -> c.isDigit() } },
                        label = { Text("Stok") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(0.7f).testTag("admin_product_stock")
                    )
                }

                Text("Kategori", style = MaterialTheme.typography.labelLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    ProductCategory.entries.forEach { cat ->
                        FilterChip(
                            selected = category == cat,
                            onClick = {
                                category = cat
                                imageKey = if (cat == ProductCategory.CONCERT_TICKET) "concert_vip" else "apk_pro"
                            },
                            label = { Text(cat.label) }
                        )
                    }
                }

                Text("Gambar Preset / URL", style = MaterialTheme.typography.labelLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("apk_pro" to "Ikon APK", "concert_vip" to "Tiket VIP", "hero_banner" to "Banner").forEach { (k, label) ->
                        FilterChip(
                            selected = imageKey == k,
                            onClick = { imageKey = k },
                            label = { Text(label) }
                        )
                    }
                }

                OutlinedTextField(
                    value = imageUrl,
                    onValueChange = { imageUrl = it },
                    label = { Text("URL Gambar (Opsional)") },
                    placeholder = { Text("https://...") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                if (category == ProductCategory.APK) {
                    OutlinedTextField(
                        value = apkVersion,
                        onValueChange = { apkVersion = it },
                        label = { Text("Versi APK (contoh: v4.2)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = apkDownloadUrl,
                        onValueChange = { apkDownloadUrl = it },
                        label = { Text("Link Download APK (Rahasia)") },
                        placeholder = { Text("https://... atau kosongkan untuk paket lisensi") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                if (category == ProductCategory.CONCERT_TICKET) {
                    OutlinedTextField(
                        value = eventDate,
                        onValueChange = { eventDate = it },
                        label = { Text("Tanggal Konser") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = eventVenue,
                        onValueChange = { eventVenue = it },
                        label = { Text("Lokasi Venue") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Tampilkan di Katalog", style = MaterialTheme.typography.bodyLarge)
                    Switch(checked = active, onCheckedChange = { active = it })
                }

                if (formError != null) {
                    Text(formError.orEmpty(), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val price = priceText.toLongOrNull() ?: 0L
                    val stock = stockText.toLongOrNull() ?: -1L
                    when {
                        name.isBlank() -> formError = "Nama produk wajib diisi."
                        description.isBlank() -> formError = "Deskripsi wajib diisi."
                        price <= 0L -> formError = "Harga harus lebih dari Rp 0."
                        stock < 0L -> formError = "Stok tidak valid."
                        else -> onSave(
                            editingProduct?.id,
                            name,
                            description,
                            price,
                            stock,
                            category,
                            imageKey,
                            imageUrl.ifBlank { null },
                            apkDownloadUrl.ifBlank { null },
                            eventDate.ifBlank { null },
                            eventVenue.ifBlank { null },
                            apkVersion.ifBlank { null },
                            active
                        )
                    }
                },
                modifier = Modifier.testTag("admin_save_product_button")
            ) {
                Text("Simpan")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Batal") }
        }
    )
}
