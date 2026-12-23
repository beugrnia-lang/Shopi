package com.example.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class ProductCategory(val label: String) {
    APK("APK Premium"),
    CONCERT_TICKET("Tiket Konser"),
    DIGITAL("Produk Digital");

    companion object {
        fun fromRaw(raw: String?): ProductCategory =
            entries.firstOrNull { it.name == raw } ?: DIGITAL
    }
}

enum class PaymentMethod(val label: String, val accountHint: String) {
    DANA("DANA", "Transfer DANA ke 082382023020"),
    GOPAY("GoPay", "Transfer GoPay ke 082382023020"),
    QRIS("QRIS", "Scan QRIS Shop Arif (082382023020)");

    companion object {
        fun fromRaw(raw: String?): PaymentMethod =
            entries.firstOrNull { it.name == raw } ?: QRIS
    }
}

enum class OrderStatus(val label: String) {
    PENDING("Menunggu Admin"),
    APPROVED("Disetujui"),
    REJECTED("Ditolak"),
    BANNED_FRAUD("Diblokir (Struk Palsu)");

    companion object {
        fun fromRaw(raw: String?): OrderStatus =
            entries.firstOrNull { it.name == raw } ?: PENDING
    }
}

@Keep
@IgnoreExtraProperties
data class Product(
    @DocumentId val id: String = "",
    val name: String = "",
    val description: String = "",
    val price: Long = 0L,
    val stock: Long = 0L,
    val category: String = ProductCategory.APK.name,
    val imageKey: String = "apk_pro",
    val imageUrl: String? = null,
    val eventDate: String? = null,
    val eventVenue: String? = null,
    val apkVersion: String? = null,
    val active: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val categoryEnum: ProductCategory
        get() = ProductCategory.fromRaw(category)
}

@Keep
@IgnoreExtraProperties
data class ProductSecret(
    @DocumentId val id: String = "",
    val apkDownloadUrl: String = "",
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val email: String = "",
    val whatsappNumber: String = "",
    val encryptedPii: String? = null,
    val banned: Boolean = false,
    val banReason: String? = null,
    val orderCount: Long = 0L,
    val fraudStrikes: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Order(
    @DocumentId val id: String = "",
    val userId: String = "",
    val buyerName: String = "",
    val whatsappNumber: String = "",
    val buyerEmail: String = "",
    val encryptedContactPayload: String = "",
    val itemsSummary: String = "",
    val itemProductIds: List<String> = emptyList(),
    val itemQuantities: List<Long> = emptyList(),
    val hasApkItem: Boolean = false,
    val hasConcertTicket: Boolean = false,
    val totalAmount: Long = 0L,
    val paymentMethod: String = PaymentMethod.QRIS.name,
    val paymentTargetAccount: String = "082382023020",
    val paymentProofRef: String = "",
    val receiptHash: String = "",
    val receiptCode: String = "",
    val status: String = OrderStatus.PENDING.name,
    val adminNote: String? = null,
    val unlockedApkUrls: List<String>? = null,
    val concertTicketCode: String? = null,
    val ticketRedeemed: Boolean = false,
    val redeemedAtEpochMs: Long? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val statusEnum: OrderStatus
        get() = OrderStatus.fromRaw(status)

    val paymentMethodEnum: PaymentMethod
        get() = PaymentMethod.fromRaw(paymentMethod)
}

data class CartItem(
    val product: Product,
    val quantity: Int
)

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}
