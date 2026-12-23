package com.example.ui

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.ShopRepository
import com.example.model.CartItem
import com.example.model.Order
import com.example.model.OrderStatus
import com.example.model.PaymentMethod
import com.example.model.Product
import com.example.model.ProductCategory
import com.example.model.UiState
import com.example.model.UserProfile
import com.example.security.CryptoManager
import com.example.security.EncryptedSessionStore
import com.example.security.SavedBuyerContact
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class DateRangeFilter(val label: String) {
    ALL("Semua Tanggal"),
    TODAY("Hari Ini"),
    LAST_7_DAYS("7 Hari"),
    LAST_30_DAYS("30 Hari")
}

data class FinancialSummary(
    val approvedRevenue: Long = 0L,
    val pendingRevenue: Long = 0L,
    val todayRevenue: Long = 0L,
    val danaRevenue: Long = 0L,
    val gopayRevenue: Long = 0L,
    val qrisRevenue: Long = 0L,
    val approvedCount: Int = 0,
    val pendingCount: Int = 0,
    val rejectedOrFraudCount: Int = 0
)

@OptIn(ExperimentalCoroutinesApi::class)
class ShopArifViewModel(
    private val repository: ShopRepository,
    private val cryptoManager: CryptoManager,
    private val sessionStore: EncryptedSessionStore,
    val currentUserId: String,
    val currentUserEmail: String,
    val currentUserName: String
) : ViewModel() {

    private val _cartItems = MutableStateFlow<List<CartItem>>(emptyList())
    val cartItems: StateFlow<List<CartItem>> = _cartItems.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _selectedCategory = MutableStateFlow<ProductCategory?>(null)
    val selectedCategory: StateFlow<ProductCategory?> = _selectedCategory.asStateFlow()

    private val _adminUnlocked = MutableStateFlow(false)
    val adminUnlocked: StateFlow<Boolean> = _adminUnlocked.asStateFlow()

    private val _adminAuthError = MutableStateFlow<String?>(null)
    val adminAuthError: StateFlow<String?> = _adminAuthError.asStateFlow()

    private val _isSubmittingOrder = MutableStateFlow(false)
    val isSubmittingOrder: StateFlow<Boolean> = _isSubmittingOrder.asStateFlow()

    private val _checkoutError = MutableStateFlow<String?>(null)
    val checkoutError: StateFlow<String?> = _checkoutError.asStateFlow()

    private val _lastCreatedOrder = MutableStateFlow<Order?>(null)
    val lastCreatedOrder: StateFlow<Order?> = _lastCreatedOrder.asStateFlow()

    private val _snackbarMessage = MutableStateFlow<String?>(null)
    val snackbarMessage: StateFlow<String?> = _snackbarMessage.asStateFlow()

    private val _ticketScanResult = MutableStateFlow<Result<Order>?>(null)
    val ticketScanResult: StateFlow<Result<Order>?> = _ticketScanResult.asStateFlow()

    private val _isVerifyingTicket = MutableStateFlow(false)
    val isVerifyingTicket: StateFlow<Boolean> = _isVerifyingTicket.asStateFlow()

    val savedContact: StateFlow<SavedBuyerContact> = sessionStore.savedContactFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), SavedBuyerContact())

    val productsState: StateFlow<UiState<List<Product>>> =
        repository.observeActiveProducts()
            .toUiStateFlow("products")
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val myProfileState: StateFlow<UiState<UserProfile?>> =
        repository.observeMyProfile(currentUserId)
            .toUiStateFlow("profile")
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val myOrdersState: StateFlow<UiState<List<Order>>> =
        repository.observeMyOrders(currentUserId)
            .toUiStateFlow("orders")
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val adminProductsState: StateFlow<UiState<List<Product>>> =
        _adminUnlocked.flatMapLatest { unlocked ->
            if (!unlocked) flowOf(UiState.Success(emptyList()))
            else repository.observeAllProductsAdmin().toUiStateFlow("admin_products")
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val adminOrdersState: StateFlow<UiState<List<Order>>> =
        _adminUnlocked.flatMapLatest { unlocked ->
            if (!unlocked) flowOf(UiState.Success(emptyList()))
            else repository.observeAllOrdersAdmin().toUiStateFlow("admin_orders")
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val adminUsersState: StateFlow<UiState<List<UserProfile>>> =
        _adminUnlocked.flatMapLatest { unlocked ->
            if (!unlocked) flowOf(UiState.Success(emptyList()))
            else repository.observeAllUsersAdmin().toUiStateFlow("admin_users")
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val isKeystoreHardwareReady: Boolean = cryptoManager.isKeystoreReady()

    init {
        viewModelScope.launch {
            Firebase.auth.currentUser?.let { user ->
                repository.ensureUserProfile(user)
            }
            if (repository.isCurrentUserBootstrappedAdmin()) {
                repository.seedInitialCatalogIfEmptyAdmin()
            }
        }
    }

    fun setSearchQuery(q: String) {
        _searchQuery.value = q
    }

    fun setSelectedCategory(cat: ProductCategory?) {
        _selectedCategory.value = cat
    }

    fun clearSnackbar() {
        _snackbarMessage.value = null
    }

    fun clearLastCreatedOrder() {
        _lastCreatedOrder.value = null
    }

    fun clearCheckoutError() {
        _checkoutError.value = null
    }

    fun clearTicketScanResult() {
        _ticketScanResult.value = null
    }

    fun addToCart(product: Product) {
        if (product.stock <= 0L) {
            _snackbarMessage.value = "Stok ${product.name} sedang habis."
            return
        }
        val current = _cartItems.value.toMutableList()
        val index = current.indexOfFirst { it.product.id == product.id }
        if (index >= 0) {
            val existing = current[index]
            if (existing.quantity >= product.stock) {
                _snackbarMessage.value = "Maksimal stok tersedia (${product.stock}) tercapai."
                return
            }
            current[index] = existing.copy(quantity = existing.quantity + 1)
        } else {
            current.add(CartItem(product = product, quantity = 1))
        }
        _cartItems.value = current
        _snackbarMessage.value = "${product.name} ditambahkan ke keranjang."
    }

    fun updateCartQuantity(productId: String, delta: Int) {
        val current = _cartItems.value.toMutableList()
        val index = current.indexOfFirst { it.product.id == productId }
        if (index < 0) return
        val item = current[index]
        val nextQty = item.quantity + delta
        if (nextQty <= 0) {
            current.removeAt(index)
        } else if (nextQty <= item.product.stock) {
            current[index] = item.copy(quantity = nextQty)
        } else {
            _snackbarMessage.value = "Stok maksimal ${item.product.stock} unit."
            return
        }
        _cartItems.value = current
    }

    fun removeFromCart(productId: String) {
        _cartItems.value = _cartItems.value.filterNot { it.product.id == productId }
    }

    fun clearCart() {
        _cartItems.value = emptyList()
    }

    fun submitOrder(
        buyerName: String,
        whatsappNumber: String,
        paymentMethod: PaymentMethod,
        paymentProofRef: String,
        proofAttachmentDigest: String
    ) {
        val cartLines = _cartItems.value.map { it.product to it.quantity }
        if (cartLines.isEmpty()) {
            _checkoutError.value = "Keranjang belanja masih kosong."
            return
        }
        viewModelScope.launch {
            _isSubmittingOrder.value = true
            _checkoutError.value = null
            val result = repository.placeOrder(
                buyerName = buyerName,
                whatsappNumber = whatsappNumber,
                paymentMethod = paymentMethod,
                paymentProofRef = paymentProofRef,
                proofAttachmentDigest = proofAttachmentDigest,
                cartLines = cartLines
            )
            _isSubmittingOrder.value = false
            result.onSuccess { order ->
                sessionStore.saveBuyerContact(buyerName, whatsappNumber)
                _cartItems.value = emptyList()
                _lastCreatedOrder.value = order
                _snackbarMessage.value = "Pesanan ${order.receiptCode} terkirim! Menunggu verifikasi Admin."
            }.onFailure { err ->
                _checkoutError.value = err.message ?: "Gagal mengirim pesanan."
            }
        }
    }

    fun unlockAdmin(passcode: String) {
        viewModelScope.launch {
            _adminAuthError.value = null
            if (!cryptoManager.verifyAdminPasscode(passcode)) {
                _adminAuthError.value = "Sandi Admin salah. Akses ditolak."
                return@launch
            }
            val isDbAdmin = repository.checkIsAdminAccount(currentUserId)
            if (!isDbAdmin) {
                _adminAuthError.value =
                    "Sandi benar, namun akun Google ($currentUserEmail) belum terdaftar sebagai Admin Firestore."
                return@launch
            }
            _adminUnlocked.value = true
            repository.seedInitialCatalogIfEmptyAdmin()
            _snackbarMessage.value = "Mode Admin Shop Arif aktif."
        }
    }

    fun lockAdmin() {
        _adminUnlocked.value = false
        _adminAuthError.value = null
    }

    fun saveProductAdmin(
        existingProductId: String?,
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
        active: Boolean,
        onDone: () -> Unit
    ) {
        viewModelScope.launch {
            val result = repository.saveProductAdmin(
                existingProductId = existingProductId,
                name = name,
                description = description,
                price = price,
                stock = stock,
                category = category,
                imageKey = imageKey,
                imageUrl = imageUrl,
                apkDownloadUrl = apkDownloadUrl,
                eventDate = eventDate,
                eventVenue = eventVenue,
                apkVersion = apkVersion,
                active = active
            )
            result.onSuccess {
                _snackbarMessage.value = if (existingProductId == null) {
                    "Produk baru berhasil ditambahkan ke katalog."
                } else {
                    "Produk berhasil diperbarui."
                }
                onDone()
            }.onFailure { err ->
                _snackbarMessage.value = err.message ?: "Gagal menyimpan produk."
            }
        }
    }

    fun deleteProductAdmin(productId: String) {
        viewModelScope.launch {
            repository.deleteProductAdmin(productId)
                .onSuccess { _snackbarMessage.value = "Produk dihapus dari katalog." }
                .onFailure { _snackbarMessage.value = it.message ?: "Gagal menghapus produk." }
        }
    }

    suspend fun loadProductSecretUrl(productId: String): String {
        return repository.getProductSecretUrlAdmin(productId)
    }

    fun approveOrder(order: Order, note: String) {
        viewModelScope.launch {
            repository.approveOrderAdmin(order, note)
                .onSuccess {
                    _snackbarMessage.value = "Pesanan ${order.receiptCode} disetujui! APK/Tiket aktif untuk pembeli."
                }
                .onFailure {
                    _snackbarMessage.value = it.message ?: "Gagal menyetujui pesanan."
                }
        }
    }

    fun rejectOrder(order: Order, reason: String) {
        viewModelScope.launch {
            repository.rejectOrderAdmin(order.id, reason)
                .onSuccess {
                    _snackbarMessage.value = "Pesanan ${order.receiptCode} ditolak."
                }
                .onFailure {
                    _snackbarMessage.value = it.message ?: "Gagal menolak pesanan."
                }
        }
    }

    fun banFraudster(order: Order, reason: String) {
        viewModelScope.launch {
            repository.banFraudOrderAndUserAdmin(order, reason)
                .onSuccess {
                    _snackbarMessage.value = "${order.buyerName} telah dibanned karena indikasi struk palsu."
                }
                .onFailure {
                    _snackbarMessage.value = it.message ?: "Gagal memblokir pengguna."
                }
        }
    }

    fun toggleUserBan(userId: String, banned: Boolean, reason: String) {
        viewModelScope.launch {
            repository.toggleUserBanAdmin(userId, banned, reason)
                .onSuccess {
                    _snackbarMessage.value = if (banned) "Pengguna dibanned." else "Ban pengguna dibuka."
                }
                .onFailure {
                    _snackbarMessage.value = it.message ?: "Gagal mengubah status pengguna."
                }
        }
    }

    fun verifyTicketBarcode(code: String, redeemNow: Boolean) {
        viewModelScope.launch {
            _isVerifyingTicket.value = true
            val result = repository.verifyTicketByCode(
                code = code,
                isAdminMode = _adminUnlocked.value,
                redeemNow = redeemNow
            )
            _isVerifyingTicket.value = false
            _ticketScanResult.value = result
        }
    }

    fun computeFinancialSummary(orders: List<Order>): FinancialSummary {
        val nowMs = System.currentTimeMillis()
        val oneDayAgo = nowMs - 24L * 60L * 60L * 1000L
        var approvedRev = 0L
        var pendingRev = 0L
        var todayRev = 0L
        var danaRev = 0L
        var gopayRev = 0L
        var qrisRev = 0L
        var approvedCnt = 0
        var pendingCnt = 0
        var rejectedFraudCnt = 0

        orders.forEach { order ->
            when (order.statusEnum) {
                OrderStatus.APPROVED -> {
                    approvedCnt++
                    approvedRev += order.totalAmount
                    val orderMs = order.createdAt?.toDate()?.time ?: 0L
                    if (orderMs >= oneDayAgo) todayRev += order.totalAmount
                    when (order.paymentMethodEnum) {
                        PaymentMethod.DANA -> danaRev += order.totalAmount
                        PaymentMethod.GOPAY -> gopayRev += order.totalAmount
                        PaymentMethod.QRIS -> qrisRev += order.totalAmount
                    }
                }
                OrderStatus.PENDING -> {
                    pendingCnt++
                    pendingRev += order.totalAmount
                }
                OrderStatus.REJECTED, OrderStatus.BANNED_FRAUD -> {
                    rejectedFraudCnt++
                }
            }
        }
        return FinancialSummary(
            approvedRevenue = approvedRev,
            pendingRevenue = pendingRev,
            todayRevenue = todayRev,
            danaRevenue = danaRev,
            gopayRevenue = gopayRev,
            qrisRevenue = qrisRev,
            approvedCount = approvedCnt,
            pendingCount = pendingCnt,
            rejectedOrFraudCount = rejectedFraudCnt
        )
    }

    private fun <T> Flow<T>.toUiStateFlow(tagSuffix: String): Flow<UiState<T>> =
        this.map<T, UiState<T>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w("ShopArifVM_$tagSuffix", "Stream error", rootError)
                emit(UiState.Error(rootError.localizedMessage ?: "Gagal memuat data"))
            }
}
