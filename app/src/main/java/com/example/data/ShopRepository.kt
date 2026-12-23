package com.example.data

import android.content.Context
import com.example.R
import com.example.model.Order
import com.example.model.OrderStatus
import com.example.model.PaymentMethod
import com.example.model.Product
import com.example.model.ProductCategory
import com.example.model.ProductSecret
import com.example.model.UserProfile
import com.example.security.CryptoManager
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.util.UUID

class ShopRepository(
    private val db: FirebaseFirestore,
    private val cryptoManager: CryptoManager,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context, cryptoManager: CryptoManager) : this(
        db = FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        ),
        cryptoManager = cryptoManager
    )

    private fun requireUserId(): String {
        return auth.currentUser?.uid
            ?: throw IllegalStateException("Silakan masuk dengan Google terlebih dahulu.")
    }

    fun isCurrentUserBootstrappedAdmin(): Boolean {
        val user = auth.currentUser ?: return false
        return user.isEmailVerified && user.email == BOOTSTRAPPED_ADMIN_EMAIL
    }

    suspend fun checkIsAdminAccount(userId: String): Boolean {
        if (isCurrentUserBootstrappedAdmin()) return true
        return try {
            val snap = db.collection("admins").document(userId).get().await()
            snap.exists()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            false
        }
    }

    fun observeActiveProducts(): Flow<List<Product>> = flow {
        val uid = requireUserId()
        val path = "products"
        emitAll(
            db.collection(path)
                .whereEqualTo("active", true)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        Product::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.createdAt?.seconds ?: 0L }
                }
                .catch { error ->
                    logStreamErrorIfActive(error, OperationType.LIST, path, uid)
                    throw error
                }
        )
    }

    fun observeAllProductsAdmin(): Flow<List<Product>> = flow {
        val uid = requireUserId()
        val path = "products"
        emitAll(
            db.collection(path)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        Product::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.createdAt?.seconds ?: 0L }
                }
                .catch { error ->
                    logStreamErrorIfActive(error, OperationType.LIST, path, uid)
                    throw error
                }
        )
    }

    fun observeMyProfile(userId: String): Flow<UserProfile?> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Akses profil pengguna tidak cocok." }
        val path = "users/$userId"
        emitAll(
            db.collection("users").document(userId)
                .snapshots()
                .map { snapshot ->
                    if (snapshot.exists()) {
                        snapshot.toObject(
                            UserProfile::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )
                    } else null
                }
                .catch { error ->
                    logStreamErrorIfActive(error, OperationType.GET, path, uid)
                    throw error
                }
        )
    }

    fun observeMyOrders(userId: String): Flow<List<Order>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Akses pesanan pengguna tidak cocok." }
        val path = "orders"
        emitAll(
            db.collection(path)
                .whereEqualTo("userId", userId)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        Order::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.createdAt?.seconds ?: 0L }
                }
                .catch { error ->
                    logStreamErrorIfActive(error, OperationType.LIST, path, uid)
                    throw error
                }
        )
    }

    fun observeAllOrdersAdmin(): Flow<List<Order>> = flow {
        val uid = requireUserId()
        val path = "orders"
        emitAll(
            db.collection(path)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        Order::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.createdAt?.seconds ?: 0L }
                }
                .catch { error ->
                    logStreamErrorIfActive(error, OperationType.LIST, path, uid)
                    throw error
                }
        )
    }

    fun observeAllUsersAdmin(): Flow<List<UserProfile>> = flow {
        val uid = requireUserId()
        val path = "users"
        emitAll(
            db.collection(path)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        UserProfile::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.createdAt?.seconds ?: 0L }
                }
                .catch { error ->
                    logStreamErrorIfActive(error, OperationType.LIST, path, uid)
                    throw error
                }
        )
    }

    suspend fun ensureUserProfile(user: FirebaseUser): Result<Unit> {
        val docPath = "users/${user.uid}"
        return try {
            val docRef = db.collection("users").document(user.uid)
            val existing = docRef.get().await()
            if (!existing.exists()) {
                val displayName = (user.displayName?.takeIf { it.isNotBlank() } ?: "Pelanggan Arif")
                    .take(100)
                val email = (user.email?.takeIf { it.isNotBlank() } ?: "${user.uid}@shoparif.app")
                    .take(160)
                val payload = mapOf(
                    "userId" to user.uid,
                    "displayName" to displayName,
                    "email" to email,
                    "whatsappNumber" to "",
                    "encryptedPii" to cryptoManager.encrypt("$displayName|$email"),
                    "banned" to false,
                    "orderCount" to 0L,
                    "fraudStrikes" to 0L,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.set(payload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun placeOrder(
        buyerName: String,
        whatsappNumber: String,
        paymentMethod: PaymentMethod,
        paymentProofRef: String,
        proofAttachmentDigest: String,
        cartLines: List<Pair<Product, Int>>
    ): Result<Order> {
        var docPath = "orders"
        return try {
            val user = auth.currentUser
                ?: throw IllegalStateException("Silakan masuk terlebih dahulu.")
            val uid = user.uid
            val cleanName = buyerName.trim()
            val cleanWa = whatsappNumber.trim().replace(" ", "").replace("-", "")
            val cleanProof = paymentProofRef.trim()

            require(cleanName.length in 2..100) { "Nama pembeli harus 2-100 karakter." }
            require(cleanWa.length in 8..25 && cleanWa.all { it.isDigit() || it == '+' }) {
                "Nomor WhatsApp tidak valid (contoh: 082382023020)."
            }
            require(cleanProof.length in 3..200) {
                "Masukkan ID Referensi / bukti transfer minimal 3 karakter."
            }
            require(cartLines.isNotEmpty() && cartLines.size <= 20) {
                "Keranjang belanja kosong atau melebihi batas item."
            }

            // Anti-fraud check 1: Detect obviously fabricated/placeholder receipt references
            val lowerProof = cleanProof.lowercase()
            val blockedTokens = listOf("palsu", "fake", "bohong", "dummy", "test123", "000000", "111111", "123456")
            if (blockedTokens.any { lowerProof == it || lowerProof.contains("bohong") || lowerProof.contains("palsu") }) {
                throw SecurityException(
                    "Indikasi struk pembayaran tidak valid terdeteksi. Gunakan bukti transfer asli."
                )
            }

            // Check profile ban state
            val userRef = db.collection("users").document(uid)
            val userSnap = userRef.get().await()
            if (userSnap.exists() && userSnap.getBoolean("banned") == true) {
                val reason = userSnap.getString("banReason") ?: "Aktivitas transaksi mencurigakan"
                throw SecurityException("Akun Anda telah dibanned: $reason")
            }

            // Anti-fraud check 2: Deduplicate payment proof reference across all orders
            val normalizedRef = "${paymentMethod.name}:${cleanProof.uppercase()}"
            val refHash = cryptoManager.sha256Hex(normalizedRef).take(64)
            val receiptRefDoc = db.collection("used_receipt_refs").document(refHash)
            val existingRef = receiptRefDoc.get().await()
            if (existingRef.exists()) {
                throw SecurityException(
                    "Bukti pembayaran ($cleanProof) sudah pernah digunakan! Penggunaan ulang struk dilarang."
                )
            }

            val totalAmount = cartLines.sumOf { (product, qty) ->
                require(qty > 0) { "Jumlah item tidak valid." }
                require(product.stock >= qty) { "Stok ${product.name} tidak mencukupi." }
                product.price * qty
            }
            require(totalAmount in 1L..500_000_000L) { "Total pembayaran di luar batas." }

            val orderId = "ord_${UUID.randomUUID().toString().replace("-", "").take(16)}"
            docPath = "orders/$orderId"

            val buyerEmail = (user.email?.takeIf { it.isNotBlank() } ?: "$uid@shoparif.app").take(160)
            val itemsSummary = cartLines.joinToString(", ") { "${it.second}x ${it.first.name}" }.take(1000)
            val itemProductIds = cartLines.map { it.first.id }
            val itemQuantities = cartLines.map { it.second.toLong() }
            val hasApk = cartLines.any { it.first.categoryEnum == ProductCategory.APK }
            val hasTicket = cartLines.any { it.first.categoryEnum == ProductCategory.CONCERT_TICKET }

            val encryptedContact = cryptoManager.encrypt("$cleanName|$cleanWa|$buyerEmail")
                .take(2000)
            val receiptCode = "SARIF-${orderId.takeLast(6).uppercase()}"
            val receiptHash = cryptoManager.sha256Hex(
                "$orderId|$uid|$totalAmount|$normalizedRef|$proofAttachmentDigest"
            )

            val orderPayload = mapOf(
                "userId" to uid,
                "buyerName" to cleanName,
                "whatsappNumber" to cleanWa,
                "buyerEmail" to buyerEmail,
                "encryptedContactPayload" to encryptedContact,
                "itemsSummary" to itemsSummary,
                "itemProductIds" to itemProductIds,
                "itemQuantities" to itemQuantities,
                "hasApkItem" to hasApk,
                "hasConcertTicket" to hasTicket,
                "totalAmount" to totalAmount,
                "paymentMethod" to paymentMethod.name,
                "paymentTargetAccount" to MERCHANT_ACCOUNT_NUMBER,
                "paymentProofRef" to cleanProof,
                "receiptHash" to receiptHash,
                "receiptCode" to receiptCode,
                "status" to OrderStatus.PENDING.name,
                "ticketRedeemed" to false,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )

            val receiptRefPayload = mapOf(
                "userId" to uid,
                "orderId" to orderId,
                "paymentProofRef" to cleanProof,
                "createdAt" to FieldValue.serverTimestamp()
            )

            val batch = db.batch()
            batch.set(db.collection("orders").document(orderId), orderPayload)
            batch.set(receiptRefDoc, receiptRefPayload)
            if (userSnap.exists()) {
                val prevCount = userSnap.getLong("orderCount") ?: 0L
                batch.update(
                    userRef,
                    mapOf(
                        "displayName" to cleanName,
                        "whatsappNumber" to cleanWa,
                        "encryptedPii" to encryptedContact,
                        "orderCount" to prevCount + 1L,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            batch.commit().await()

            val createdSnap = db.collection("orders").document(orderId).get().await()
            val createdOrder = createdSnap.toObject(
                Order::class.java,
                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
            ) ?: Order(
                id = orderId,
                userId = uid,
                buyerName = cleanName,
                whatsappNumber = cleanWa,
                buyerEmail = buyerEmail,
                encryptedContactPayload = encryptedContact,
                itemsSummary = itemsSummary,
                itemProductIds = itemProductIds,
                itemQuantities = itemQuantities,
                hasApkItem = hasApk,
                hasConcertTicket = hasTicket,
                totalAmount = totalAmount,
                paymentMethod = paymentMethod.name,
                paymentTargetAccount = MERCHANT_ACCOUNT_NUMBER,
                paymentProofRef = cleanProof,
                receiptHash = receiptHash,
                receiptCode = receiptCode,
                status = OrderStatus.PENDING.name,
                ticketRedeemed = false
            )
            Result.success(createdOrder)
        } catch (e: CancellationException) {
            throw e
        } catch (e: SecurityException) {
            Result.failure(e)
        } catch (e: IllegalArgumentException) {
            Result.failure(e)
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun saveProductAdmin(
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
        active: Boolean
    ): Result<Unit> {
        val productId = existingProductId?.takeIf { it.isNotBlank() }
            ?: "prod_${UUID.randomUUID().toString().replace("-", "").take(12)}"
        val docPath = "products/$productId"
        return try {
            requireUserId()
            require(name.trim().length in 1..120) { "Nama produk harus 1-120 karakter." }
            require(description.trim().length in 1..1500) { "Deskripsi harus 1-1500 karakter." }
            require(price in 1L..100_000_000L) { "Harga harus lebih dari Rp 0." }
            require(stock in 0L..1_000_000L) { "Stok tidak valid." }

            val baseFields = mutableMapOf<String, Any?>(
                "name" to name.trim(),
                "description" to description.trim(),
                "price" to price,
                "stock" to stock,
                "category" to category.name,
                "imageKey" to imageKey.ifBlank { "apk_pro" },
                "imageUrl" to imageUrl?.trim()?.takeIf { it.isNotBlank() },
                "eventDate" to eventDate?.trim()?.takeIf { it.isNotBlank() },
                "eventVenue" to eventVenue?.trim()?.takeIf { it.isNotBlank() },
                "apkVersion" to apkVersion?.trim()?.takeIf { it.isNotBlank() },
                "active" to active,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            val batch = db.batch()
            val productRef = db.collection("products").document(productId)
            if (existingProductId == null) {
                baseFields["createdAt"] = FieldValue.serverTimestamp()
                @Suppress("UNCHECKED_CAST")
                batch.set(productRef, baseFields.filterValues { it != null } as Map<String, Any>)
            } else {
                // On edit, update fields cleanly without touching createdAt
                val existingSnap = productRef.get().await()
                val updatePayload = baseFields.filterValues { it != null }.toMutableMap()
                if (!existingSnap.exists()) {
                    updatePayload["createdAt"] = FieldValue.serverTimestamp()
                    @Suppress("UNCHECKED_CAST")
                    batch.set(productRef, updatePayload as Map<String, Any>)
                } else {
                    @Suppress("UNCHECKED_CAST")
                    batch.update(productRef, updatePayload as Map<String, Any>)
                }
            }

            if (category == ProductCategory.APK || !apkDownloadUrl.isNullOrBlank()) {
                val safeUrl = apkDownloadUrl?.trim()?.takeIf { it.isNotBlank() }
                    ?: "shoparif://package/$productId"
                val secretRef = db.collection("product_secrets").document(productId)
                batch.set(
                    secretRef,
                    mapOf(
                        "apkDownloadUrl" to safeUrl.take(2000),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteProductAdmin(productId: String): Result<Unit> {
        val docPath = "products/$productId"
        return try {
            requireUserId()
            val batch = db.batch()
            batch.delete(db.collection("products").document(productId))
            batch.delete(db.collection("product_secrets").document(productId))
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun getProductSecretUrlAdmin(productId: String): String {
        return try {
            val snap = db.collection("product_secrets").document(productId).get().await()
            snap.getString("apkDownloadUrl").orEmpty()
        } catch (_: Exception) {
            ""
        }
    }

    suspend fun approveOrderAdmin(order: Order, adminNote: String): Result<Unit> {
        val docPath = "orders/${order.id}"
        return try {
            requireUserId()
            val unlockedUrls = mutableListOf<String>()
            val batch = db.batch()

            order.itemProductIds.forEachIndexed { index, productId ->
                val prodSnap = db.collection("products").document(productId).get().await()
                if (prodSnap.exists()) {
                    val currentStock = prodSnap.getLong("stock") ?: 0L
                    val qty = order.itemQuantities.getOrElse(index) { 1L }
                    val newStock = (currentStock - qty).coerceAtLeast(0L)
                    batch.update(
                        db.collection("products").document(productId),
                        mapOf(
                            "stock" to newStock,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                    if (prodSnap.getString("category") == ProductCategory.APK.name) {
                        val secretSnap = db.collection("product_secrets").document(productId).get().await()
                        val url = secretSnap.getString("apkDownloadUrl")
                            ?.takeIf { it.isNotBlank() }
                            ?: "shoparif://package/$productId"
                        unlockedUrls.add("${prodSnap.getString("name") ?: productId}|$url")
                    }
                }
            }

            val ticketCode = if (order.hasConcertTicket) {
                val sig = cryptoManager.sha256Hex("${order.id}:${order.receiptHash}:TICKET")
                    .take(8)
                    .uppercase()
                "ARIF-TIX-${order.receiptCode.removePrefix("SARIF-")}-$sig"
            } else null

            val updateMap = mutableMapOf<String, Any?>(
                "status" to OrderStatus.APPROVED.name,
                "adminNote" to adminNote.ifBlank { "Pembayaran terverifikasi oleh Admin Shop Arif" },
                "unlockedApkUrls" to if (unlockedUrls.isNotEmpty()) unlockedUrls else null,
                "concertTicketCode" to ticketCode,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            @Suppress("UNCHECKED_CAST")
            batch.update(
                db.collection("orders").document(order.id),
                updateMap.filterValues { it != null } as Map<String, Any>
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun rejectOrderAdmin(orderId: String, reason: String): Result<Unit> {
        val docPath = "orders/$orderId"
        return try {
            requireUserId()
            db.collection("orders").document(orderId).update(
                mapOf(
                    "status" to OrderStatus.REJECTED.name,
                    "adminNote" to reason.ifBlank { "Bukti transfer tidak ditemukan atau nominal tidak sesuai." },
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun banFraudOrderAndUserAdmin(order: Order, reason: String): Result<Unit> {
        val docPath = "orders/${order.id}"
        return try {
            requireUserId()
            val cleanReason = reason.ifBlank { "Terdeteksi mengirim struk pembayaran palsu / manipulatif" }.take(300)
            val batch = db.batch()
            batch.update(
                db.collection("orders").document(order.id),
                mapOf(
                    "status" to OrderStatus.BANNED_FRAUD.name,
                    "adminNote" to cleanReason,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            val userRef = db.collection("users").document(order.userId)
            val userSnap = userRef.get().await()
            if (userSnap.exists()) {
                val strikes = (userSnap.getLong("fraudStrikes") ?: 0L) + 1L
                batch.update(
                    userRef,
                    mapOf(
                        "banned" to true,
                        "banReason" to cleanReason,
                        "fraudStrikes" to strikes,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun toggleUserBanAdmin(userId: String, banned: Boolean, reason: String): Result<Unit> {
        val docPath = "users/$userId"
        return try {
            requireUserId()
            val payload = mutableMapOf<String, Any>(
                "banned" to banned,
                "banReason" to if (banned) reason.ifBlank { "Diblokir oleh Admin Shop Arif" }.take(300) else "",
                "updatedAt" to FieldValue.serverTimestamp()
            )
            db.collection("users").document(userId).update(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun verifyTicketByCode(
        code: String,
        isAdminMode: Boolean,
        redeemNow: Boolean
    ): Result<Order> {
        val cleanCode = code.trim()
        return try {
            val uid = requireUserId()
            require(cleanCode.isNotBlank()) { "Kode tiket kosong." }
            val query = if (isAdminMode) {
                db.collection("orders").whereEqualTo("concertTicketCode", cleanCode)
            } else {
                db.collection("orders")
                    .whereEqualTo("userId", uid)
                    .whereEqualTo("concertTicketCode", cleanCode)
            }
            val snap = query.get().await()
            val doc = snap.documents.firstOrNull()
                ?: throw NoSuchElementException("Tiket konser tidak ditemukan atau belum disetujui Admin.")
            val order = doc.toObject(
                Order::class.java,
                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
            ) ?: throw IllegalStateException("Data tiket tidak valid.")

            if (order.statusEnum != OrderStatus.APPROVED) {
                throw IllegalStateException("Tiket belum aktif (Status: ${order.statusEnum.label}).")
            }

            if (redeemNow && isAdminMode && !order.ticketRedeemed) {
                val nowMs = System.currentTimeMillis()
                db.collection("orders").document(order.id).update(
                    mapOf(
                        "ticketRedeemed" to true,
                        "redeemedAtEpochMs" to nowMs,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
                return Result.success(order.copy(ticketRedeemed = true, redeemedAtEpochMs = nowMs))
            }
            Result.success(order)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (e !is NoSuchElementException && e !is IllegalStateException && e !is IllegalArgumentException) {
                handleFirestoreError(e, OperationType.GET, "orders")
            }
            Result.failure(e)
        }
    }

    suspend fun seedInitialCatalogIfEmptyAdmin(): Result<Unit> {
        return try {
            requireUserId()
            val existing = db.collection("products").limit(1).get().await()
            if (!existing.isEmpty) return Result.success(Unit)

            val seeds = listOf(
                Triple(
                    "prod_apk_stream",
                    mapOf(
                        "name" to "ArifStream Pro APK v4.2",
                        "description" to "Aplikasi streaming & utilitas multimedia bebas iklan dengan akselerasi perangkat keras. Lisensi resmi aktif setelah konfirmasi QRIS/DANA/GoPay.",
                        "price" to 75000L,
                        "stock" to 50L,
                        "category" to ProductCategory.APK.name,
                        "imageKey" to "apk_pro",
                        "apkVersion" to "v4.2.0",
                        "active" to true,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    ),
                    "shoparif://package/arifstream-pro-v4.2.apk"
                ),
                Triple(
                    "prod_apk_booster",
                    mapOf(
                        "name" to "GameTurbo Ultra APK",
                        "description" to "Optimasi frame-rate dan stabilitas jaringan rendah latensi untuk game kompetitif Android. Mendukung auto-download setelah disetujui Admin.",
                        "price" to 55000L,
                        "stock" to 35L,
                        "category" to ProductCategory.APK.name,
                        "imageKey" to "apk_pro",
                        "apkVersion" to "v2.9.1",
                        "active" to true,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    ),
                    "shoparif://package/gameturbo-ultra-v2.9.apk"
                ),
                Triple(
                    "prod_tix_vip",
                    mapOf(
                        "name" to "Arif Music Fest 2026 - VIP Pass",
                        "description" to "Tiket konser VIP akses fast-track + merchandise eksklusif. Dilengkapi e-ticket barcode terenkripsi untuk scan masuk di pintu venue.",
                        "price" to 350000L,
                        "stock" to 100L,
                        "category" to ProductCategory.CONCERT_TICKET.name,
                        "imageKey" to "concert_vip",
                        "eventDate" to "28 Agu 2026 • 19:00 WIB",
                        "eventVenue" to "GBK Senayan, Jakarta",
                        "active" to true,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    ),
                    null
                ),
                Triple(
                    "prod_tix_reg",
                    mapOf(
                        "name" to "Indie Night Showcase - Festival",
                        "description" to "Tiket kategori Festival berdiri dengan panggung 360 derajat. Barcode tiket langsung aktif setelah Admin menyetujui pembayaran.",
                        "price" to 150000L,
                        "stock" to 200L,
                        "category" to ProductCategory.CONCERT_TICKET.name,
                        "imageKey" to "concert_vip",
                        "eventDate" to "15 Sep 2026 • 18:30 WIB",
                        "eventVenue" to "Eldorado Dome, Bandung",
                        "active" to true,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    ),
                    null
                )
            )

            val batch = db.batch()
            seeds.forEach { (id, payload, secretUrl) ->
                batch.set(db.collection("products").document(id), payload)
                if (secretUrl != null) {
                    batch.set(
                        db.collection("product_secrets").document(id),
                        mapOf(
                            "apkDownloadUrl" to secretUrl,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "products")
            Result.failure(e)
        }
    }

    private fun logStreamErrorIfActive(
        error: Throwable,
        operationType: OperationType,
        path: String,
        expectedUid: String
    ) {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) return
        val exceptionToLog = firestoreError ?: (error as? Exception)
        if (exceptionToLog != null && auth.currentUser?.uid == expectedUid) {
            handleFirestoreError(exceptionToLog, operationType, path)
        }
    }

    companion object {
        const val MERCHANT_ACCOUNT_NUMBER = "082382023020"
        const val BOOTSTRAPPED_ADMIN_EMAIL = "arifinkhalifah531@gmail.com"
    }
}
