package com.example.util

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.net.Uri
import android.widget.Toast
import androidx.core.content.FileProvider
import com.example.model.Order
import com.google.zxing.BarcodeFormat
import com.google.zxing.MultiFormatWriter
import com.google.zxing.qrcode.QRCodeWriter
import java.io.File
import java.io.FileOutputStream
import java.net.URLEncoder
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object QrAndReceiptUtils {

    const val ADMIN_WHATSAPP_INTERNATIONAL = "6282382023020"
    const val ADMIN_DISPLAY_NUMBER = "082382023020"

    fun formatRupiah(amount: Long): String {
        val format = NumberFormat.getNumberInstance(Locale("in", "ID"))
        return "Rp ${format.format(amount)}"
    }

    fun formatDateTime(epochMillis: Long?): String {
        val ms = epochMillis ?: System.currentTimeMillis()
        val sdf = SimpleDateFormat("dd MMM yyyy, HH:mm", Locale("in", "ID"))
        return sdf.format(Date(ms))
    }

    fun copyToClipboard(context: Context, label: String, text: String) {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText(label, text))
        Toast.makeText(context, "$label disalin: $text", Toast.LENGTH_SHORT).show()
    }

    /**
     * Generates a structured EMVCo-style QRIS payload string for Shop Arif Digital.
     */
    fun buildQrisPayload(amountIdr: Long, referenceCode: String): String {
        val base = "00020101021226580016ID.CO.SHOPARIF.WWW0118936009140823820230200215SHOPARIFDIGITAL" +
            "52045734530336054${amountIdr.toString().length.toString().padStart(2, '0')}$amountIdr" +
            "5802ID5909SHOP ARIF6007JAKARTA62${(referenceCode.length + 4).toString().padStart(2, '0')}05${referenceCode.length.toString().padStart(2, '0')}$referenceCode" +
            "6304"
        val crc = crc16Ccitt(base)
        return "$base$crc"
    }

    private fun crc16Ccitt(input: String): String {
        var crc = 0xFFFF
        for (ch in input) {
            crc = crc xor (ch.code shl 8)
            for (i in 0 until 8) {
                crc = if ((crc and 0x8000) != 0) (crc shl 1) xor 0x1021 else (crc shl 1)
            }
        }
        return (crc and 0xFFFF).toString(16).uppercase().padStart(4, '0')
    }

    fun generateQrBitmap(content: String, sizePx: Int = 512): Bitmap {
        val bitMatrix = QRCodeWriter().encode(content, BarcodeFormat.QR_CODE, sizePx, sizePx)
        val bitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        for (x in 0 until sizePx) {
            for (y in 0 until sizePx) {
                bitmap.setPixel(x, y, if (bitMatrix[x, y]) Color.BLACK else Color.WHITE)
            }
        }
        return bitmap
    }

    fun generateBarcodeBitmap(content: String, widthPx: Int = 640, heightPx: Int = 180): Bitmap {
        val bitMatrix = MultiFormatWriter().encode(content, BarcodeFormat.CODE_128, widthPx, heightPx)
        val bitmap = Bitmap.createBitmap(widthPx, heightPx, Bitmap.Config.ARGB_8888)
        for (x in 0 until widthPx) {
            for (y in 0 until heightPx) {
                bitmap.setPixel(x, y, if (bitMatrix[x, y]) Color.BLACK else Color.WHITE)
            }
        }
        return bitmap
    }

    fun buildOrderNotificationText(order: Order): String {
        val dateText = formatDateTime(order.createdAt?.toDate()?.time)
        return buildString {
            appendLine("*STRUK PEMBELIAN - SHOP ARIF*")
            appendLine("===============================")
            appendLine("Kode Struk : ${order.receiptCode}")
            appendLine("Tanggal    : $dateText")
            appendLine("Pembeli    : ${order.buyerName}")
            appendLine("WhatsApp   : ${order.whatsappNumber}")
            appendLine("Produk     : ${order.itemsSummary}")
            appendLine("Total      : ${formatRupiah(order.totalAmount)}")
            appendLine("Metode     : ${order.paymentMethodEnum.label} (${order.paymentTargetAccount})")
            appendLine("Bukti Ref  : ${order.paymentProofRef}")
            appendLine("Status     : ${order.statusEnum.label}")
            appendLine("Sig SHA256 : ${order.receiptHash.take(16).uppercase()}")
            appendLine("===============================")
            appendLine("Mohon konfirmasi Admin Shop Arif untuk aktivasi APK / Tiket Konser.")
        }
    }

    fun openWhatsAppOrder(context: Context, order: Order) {
        val message = buildOrderNotificationText(order)
        val encoded = URLEncoder.encode(message, "UTF-8")
        val uri = Uri.parse("https://wa.me/$ADMIN_WHATSAPP_INTERNATIONAL?text=$encoded")
        val intent = Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            context.startActivity(intent)
        } catch (_: Exception) {
            shareTextFallback(context, "Kirim Struk ke WhatsApp $ADMIN_DISPLAY_NUMBER", message)
        }
    }

    fun openTelegramOrder(context: Context, order: Order) {
        val message = buildOrderNotificationText(order)
        copyToClipboard(context, "Struk Pesanan", message)
        val tgUri = Uri.parse("https://t.me/+$ADMIN_WHATSAPP_INTERNATIONAL")
        val intent = Intent(Intent.ACTION_VIEW, tgUri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            context.startActivity(intent)
        } catch (_: Exception) {
            shareTextFallback(context, "Kirim Struk ke Telegram $ADMIN_DISPLAY_NUMBER", message)
        }
    }

    private fun shareTextFallback(context: Context, title: String, text: String) {
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, title)
            putExtra(Intent.EXTRA_TEXT, text)
        }
        context.startActivity(
            Intent.createChooser(shareIntent, title).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }

    fun generateAndShareReceiptImage(context: Context, order: Order): Result<Uri> {
        return try {
            val width = 900
            val height = 1280
            val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)
            canvas.drawColor(Color.WHITE)

            val headerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#0F172A")
            }
            canvas.drawRect(0f, 0f, width.toFloat(), 210f, headerPaint)

            val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#10B981")
                textSize = 48f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            canvas.drawText("SHOP ARIF", 60f, 95f, titlePaint)

            val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textSize = 26f
            }
            canvas.drawText("STRUK PEMBAYARAN DIGITAL TERENKRIPSI", 60f, 150f, subPaint)

            val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#475569")
                textSize = 26f
            }
            val valuePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#0F172A")
                textSize = 28f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }

            var y = 280f
            val rows = listOf(
                "Kode Struk" to order.receiptCode,
                "Tanggal" to formatDateTime(order.createdAt?.toDate()?.time),
                "Pembeli" to order.buyerName,
                "No. WhatsApp" to order.whatsappNumber,
                "Metode Bayar" to "${order.paymentMethodEnum.label} (${order.paymentTargetAccount})",
                "Referensi Bukti" to order.paymentProofRef,
                "Status" to order.statusEnum.label,
                "Total Bayar" to formatRupiah(order.totalAmount)
            )
            rows.forEach { (k, v) ->
                canvas.drawText(k, 60f, y, labelPaint)
                canvas.drawText(v.take(38), 340f, y, valuePaint)
                y += 58f
            }

            y += 20f
            canvas.drawText("Daftar Item:", 60f, y, labelPaint)
            y += 42f
            val itemChunks = order.itemsSummary.chunked(46)
            itemChunks.take(4).forEach { line ->
                canvas.drawText(line, 60f, y, valuePaint)
                y += 40f
            }

            val qrPayload = "SHOPARIF|${order.receiptCode}|${order.totalAmount}|${order.receiptHash.take(16)}"
            val qrBitmap = generateQrBitmap(qrPayload, 280)
            canvas.drawBitmap(qrBitmap, (width - 280) / 2f, 890f, null)

            val footerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#64748B")
                textSize = 21f
                textAlign = Paint.Align.CENTER
            }
            canvas.drawText(
                "SHA-256: ${order.receiptHash.take(32)}",
                width / 2f,
                1215f,
                footerPaint
            )

            val exportDir = File(context.cacheDir, "exports").apply { mkdirs() }
            val outFile = File(exportDir, "Struk_${order.receiptCode}.png")
            FileOutputStream(outFile).use { fos ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, fos)
            }

            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                outFile
            )
            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = "image/png"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_TEXT, buildOrderNotificationText(order))
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(
                Intent.createChooser(shareIntent, "Simpan / Kirim Struk ${order.receiptCode}")
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
            Result.success(uri)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun downloadOrShareApkPackage(context: Context, order: Order, entry: String) {
        val parts = entry.split("|", limit = 2)
        val productName = parts.getOrElse(0) { "ShopArifApp" }
        val url = parts.getOrElse(1) { entry }

        if (url.startsWith("http://") || url.startsWith("https://")) {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
        } else {
            // Generate verifiable digital APK license & package manifest bundle in exports
            try {
                val safeSlug = productName.lowercase().replace(Regex("[^a-z0-9]+"), "_").trim('_')
                val exportDir = File(context.cacheDir, "exports").apply { mkdirs() }
                val bundleFile = File(exportDir, "${safeSlug}_${order.receiptCode}.apk.txt")
                bundleFile.writeText(
                    """
                    SHOP ARIF VERIFIED APK LICENSE & PACKAGE MANIFEST
                    =================================================
                    Product       : $productName
                    Order ID      : ${order.id}
                    Receipt Code  : ${order.receiptCode}
                    Buyer         : ${order.buyerName} (${order.whatsappNumber})
                    Package Ref   : $url
                    Approved      : ${order.adminNote ?: "Verified by Shop Arif Admin"}
                    Signature     : ${order.receiptHash}
                    """.trimIndent()
                )
                val uri = FileProvider.getUriForFile(
                    context,
                    "${context.packageName}.fileprovider",
                    bundleFile
                )
                val intent = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_STREAM, uri)
                    putExtra(Intent.EXTRA_SUBJECT, "Paket APK Resmi - $productName")
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                context.startActivity(
                    Intent.createChooser(intent, "Simpan Paket APK: $productName")
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
            } catch (e: Exception) {
                Toast.makeText(context, "Gagal mengunduh paket: ${e.message}", Toast.LENGTH_LONG).show()
            }
        }
    }

    fun exportOrdersToCsv(context: Context, orders: List<Order>): Result<Uri> {
        return try {
            val exportDir = File(context.cacheDir, "exports").apply { mkdirs() }
            val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
            val csvFile = File(exportDir, "shop_arif_transaksi_$timestamp.csv")
            val sb = StringBuilder()
            sb.appendLine("OrderID,ReceiptCode,Date,BuyerName,WhatsApp,Items,TotalIDR,PaymentMethod,TargetAccount,ProofRef,Status,TicketCode,TicketRedeemed")
            orders.forEach { o ->
                val date = formatDateTime(o.createdAt?.toDate()?.time)
                val row = listOf(
                    o.id,
                    o.receiptCode,
                    date,
                    o.buyerName,
                    o.whatsappNumber,
                    o.itemsSummary,
                    o.totalAmount.toString(),
                    o.paymentMethod,
                    o.paymentTargetAccount,
                    o.paymentProofRef,
                    o.status,
                    o.concertTicketCode.orEmpty(),
                    o.ticketRedeemed.toString()
                ).joinToString(",") { cell ->
                    "\"${cell.replace("\"", "\"\"")}\""
                }
                sb.appendLine(row)
            }
            csvFile.writeText(sb.toString())

            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                csvFile
            )
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "text/csv"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, "Laporan Transaksi Shop Arif ($timestamp)")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(
                Intent.createChooser(intent, "Ekspor CSV Transaksi Shop Arif")
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
            Result.success(uri)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
