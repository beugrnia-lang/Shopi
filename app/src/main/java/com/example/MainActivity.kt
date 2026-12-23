package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.ShopRepository
import com.example.security.CryptoManager
import com.example.security.EncryptedSessionStore
import com.example.ui.ShopArifViewModel
import com.example.ui.auth.AuthScreen
import com.example.ui.screens.AdminDashboardScreen
import com.example.ui.screens.CartCheckoutSheet
import com.example.ui.screens.OrdersScreen
import com.example.ui.screens.ProfileSecurityScreen
import com.example.ui.screens.ReceiptDialog
import com.example.ui.screens.StorefrontScreen
import com.example.ui.screens.TicketScannerScreen
import com.example.ui.theme.ShopArifTheme
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

enum class ShopTab(val label: String, val icon: ImageVector) {
    STORE("Toko", Icons.Default.Storefront),
    ORDERS("Pesanan", Icons.Default.ReceiptLong),
    SCANNER("Scan Tiket", Icons.Default.QrCodeScanner),
    ADMIN("Admin", Icons.Default.AdminPanelSettings),
    PROFILE("Profil", Icons.Default.Person)
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            ShopArifTheme {
                AppContent()
            }
        }
    }
}

@Composable
fun AppContent() {
    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    val user = currentUser
    if (user == null) {
        AuthScreen(onAuthSuccess = { currentUser = Firebase.auth.currentUser })
    } else {
        key(user.uid) {
            ShopArifMainShell(
                currentUserId = user.uid,
                currentUserEmail = user.email.orEmpty(),
                currentUserName = user.displayName.orEmpty()
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ShopArifMainShell(
    currentUserId: String,
    currentUserEmail: String,
    currentUserName: String
) {
    val viewModel: ShopArifViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY])
                val databaseId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(databaseId)
                val crypto = CryptoManager()
                val repo = ShopRepository(db = db, cryptoManager = crypto)
                val sessionStore = EncryptedSessionStore(app.applicationContext, crypto)
                ShopArifViewModel(
                    repository = repo,
                    cryptoManager = crypto,
                    sessionStore = sessionStore,
                    currentUserId = currentUserId,
                    currentUserEmail = currentUserEmail,
                    currentUserName = currentUserName
                )
            }
        }
    )

    val productsState by viewModel.productsState.collectAsStateWithLifecycle()
    val profileState by viewModel.myProfileState.collectAsStateWithLifecycle()
    val ordersState by viewModel.myOrdersState.collectAsStateWithLifecycle()
    val adminUnlocked by viewModel.adminUnlocked.collectAsStateWithLifecycle()
    val adminAuthError by viewModel.adminAuthError.collectAsStateWithLifecycle()
    val adminProductsState by viewModel.adminProductsState.collectAsStateWithLifecycle()
    val adminOrdersState by viewModel.adminOrdersState.collectAsStateWithLifecycle()
    val adminUsersState by viewModel.adminUsersState.collectAsStateWithLifecycle()
    val cartItems by viewModel.cartItems.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val selectedCategory by viewModel.selectedCategory.collectAsStateWithLifecycle()
    val savedContact by viewModel.savedContact.collectAsStateWithLifecycle()
    val isSubmittingOrder by viewModel.isSubmittingOrder.collectAsStateWithLifecycle()
    val checkoutError by viewModel.checkoutError.collectAsStateWithLifecycle()
    val lastCreatedOrder by viewModel.lastCreatedOrder.collectAsStateWithLifecycle()
    val snackbarMessage by viewModel.snackbarMessage.collectAsStateWithLifecycle()
    val ticketScanResult by viewModel.ticketScanResult.collectAsStateWithLifecycle()
    val isVerifyingTicket by viewModel.isVerifyingTicket.collectAsStateWithLifecycle()

    var currentTab by remember { mutableStateOf(ShopTab.STORE) }
    var showCartSheet by remember { mutableStateOf(false) }

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(snackbarMessage) {
        val msg = snackbarMessage
        if (msg != null) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearSnackbar()
        }
    }

    if (currentTab != ShopTab.STORE) {
        BackHandler {
            currentTab = ShopTab.STORE
        }
    }

    val isExpandedWidth = LocalConfiguration.current.screenWidthDp >= 640
    val cartCount = remember(cartItems) { cartItems.sumOf { it.quantity } }

    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            CenterAlignedTopAppBar(
                title = { Text("Shop Arif", style = MaterialTheme.typography.titleLarge) },
                actions = {
                    IconButton(
                        onClick = { showCartSheet = true },
                        modifier = Modifier.testTag("top_cart_button")
                    ) {
                        BadgedBox(
                            badge = {
                                if (cartCount > 0) {
                                    Badge { Text(cartCount.toString()) }
                                }
                            }
                        ) {
                            Icon(Icons.Default.Storefront, contentDescription = "Buka keranjang")
                        }
                    }
                }
            )
        },
        bottomBar = {
            if (!isExpandedWidth) {
                NavigationBar {
                    ShopTab.entries.forEach { tab ->
                        NavigationBarItem(
                            selected = currentTab == tab,
                            onClick = { currentTab = tab },
                            icon = { Icon(tab.icon, contentDescription = tab.label) },
                            label = { Text(tab.label, maxLines = 1) },
                            modifier = Modifier.testTag("nav_${tab.name.lowercase()}")
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            if (isExpandedWidth) {
                NavigationRail {
                    ShopTab.entries.forEach { tab ->
                        NavigationRailItem(
                            selected = currentTab == tab,
                            onClick = { currentTab = tab },
                            icon = { Icon(tab.icon, contentDescription = tab.label) },
                            label = { Text(tab.label) },
                            modifier = Modifier.testTag("rail_${tab.name.lowercase()}")
                        )
                    }
                }
            }

            Box(modifier = Modifier.weight(1f).fillMaxSize()) {
                when (currentTab) {
                    ShopTab.STORE -> StorefrontScreen(
                        productsState = productsState,
                        userProfileState = profileState,
                        cartItems = cartItems,
                        searchQuery = searchQuery,
                        selectedCategory = selectedCategory,
                        onSearchQueryChange = viewModel::setSearchQuery,
                        onCategorySelect = viewModel::setSelectedCategory,
                        onAddToCart = viewModel::addToCart,
                        onOpenCart = { showCartSheet = true }
                    )

                    ShopTab.ORDERS -> OrdersScreen(
                        ordersState = ordersState,
                        onOpenTicketScanner = { currentTab = ShopTab.SCANNER }
                    )

                    ShopTab.SCANNER -> TicketScannerScreen(
                        isAdminUnlocked = adminUnlocked,
                        isVerifying = isVerifyingTicket,
                        scanResult = ticketScanResult,
                        onVerifyBarcode = viewModel::verifyTicketBarcode,
                        onClearResult = viewModel::clearTicketScanResult
                    )

                    ShopTab.ADMIN -> AdminDashboardScreen(
                        adminUnlocked = adminUnlocked,
                        adminAuthError = adminAuthError,
                        productsState = adminProductsState,
                        ordersState = adminOrdersState,
                        usersState = adminUsersState,
                        computeFinancialSummary = viewModel::computeFinancialSummary,
                        onUnlockAdmin = viewModel::unlockAdmin,
                        onLockAdmin = viewModel::lockAdmin,
                        onLoadSecretUrl = viewModel::loadProductSecretUrl,
                        onSaveProduct = viewModel::saveProductAdmin,
                        onDeleteProduct = viewModel::deleteProductAdmin,
                        onApproveOrder = viewModel::approveOrder,
                        onRejectOrder = viewModel::rejectOrder,
                        onBanFraudster = viewModel::banFraudster,
                        onToggleUserBan = viewModel::toggleUserBan
                    )

                    ShopTab.PROFILE -> ProfileSecurityScreen(
                        userEmail = currentUserEmail,
                        userName = currentUserName,
                        userId = currentUserId,
                        profileState = profileState,
                        savedContact = savedContact,
                        isKeystoreReady = viewModel.isKeystoreHardwareReady,
                        adminUnlocked = adminUnlocked,
                        onOpenAdminTab = { currentTab = ShopTab.ADMIN }
                    )
                }
            }
        }
    }

    if (showCartSheet) {
        CartCheckoutSheet(
            cartItems = cartItems,
            savedContact = savedContact,
            defaultUserName = currentUserName,
            isSubmitting = isSubmittingOrder,
            checkoutError = checkoutError,
            onUpdateQuantity = viewModel::updateCartQuantity,
            onRemoveItem = viewModel::removeFromCart,
            onSubmitOrder = { name, wa, method, ref, digest ->
                viewModel.submitOrder(name, wa, method, ref, digest)
            },
            onDismiss = {
                viewModel.clearCheckoutError()
                showCartSheet = false
            }
        )
    }

    lastCreatedOrder?.let { createdOrder ->
        showCartSheet = false
        ReceiptDialog(
            order = createdOrder,
            onDismiss = {
                viewModel.clearLastCreatedOrder()
                currentTab = ShopTab.ORDERS
            }
        )
    }
}
