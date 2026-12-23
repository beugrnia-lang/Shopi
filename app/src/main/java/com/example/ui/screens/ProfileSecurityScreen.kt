package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import com.example.model.UiState
import com.example.model.UserProfile
import com.example.security.SavedBuyerContact
import com.example.ui.auth.signOutUser

@Composable
fun ProfileSecurityScreen(
    userEmail: String,
    userName: String,
    userId: String,
    profileState: UiState<UserProfile?>,
    savedContact: SavedBuyerContact,
    isKeystoreReady: Boolean,
    adminUnlocked: Boolean,
    onOpenAdminTab: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = CredentialManager.create(context)
    val profile = (profileState as? UiState.Success)?.data

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text("Profil & Keamanan Data", style = MaterialTheme.typography.headlineMedium)

        Card(
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            Icons.Default.Person,
                            contentDescription = "Profil",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                    Column {
                        Text(userName.ifBlank { "Pelanggan Shop Arif" }, style = MaterialTheme.typography.titleLarge)
                        Text(userEmail, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                Text("UID: $userId", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (savedContact.whatsappNumber.isNotBlank()) {
                    Text(
                        "WhatsApp Tersimpan (Terenkripsi): ${savedContact.whatsappNumber}",
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
                if (profile != null) {
                    Text(
                        "Total Pesanan: ${profile.orderCount} • Status Akun: ${if (profile.banned) "DIBLOKIR" else "Aktif & Terpercaya"}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (profile.banned) MaterialTheme.colorScheme.error else Color(0xFF059669)
                    )
                }
            }
        }

        Card(
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = Color(0xFF0F172A)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Default.Lock, contentDescription = null, tint = Color(0xFF10B981))
                    Text(
                        text = "Standar Enkripsi Tinggi Aktif",
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White
                    )
                }
                SecurityBullet("Android Keystore AES-256-GCM", if (isKeystoreReady) "Kunci Hardware Aktif" else "Aktif (Fallback Mode)")
                SecurityBullet("Hash Integritas Struk", "SHA-256 + Anti-Reuse Deduplication")
                SecurityBullet("Isolasi Cloud Firestore", "Zero-Trust Rules per UID + TLS 1.3")
                SecurityBullet("Deteksi Penipuan", "Auto-blokir akun untuk bukti transfer palsu")
            }
        }

        Button(
            onClick = onOpenAdminTab,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .testTag("open_admin_portal_button")
        ) {
            Icon(Icons.Default.AdminPanelSettings, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text(if (adminUnlocked) "Buka Dashboard Admin (Aktif)" else "Masuk Halaman Admin (Khusus Owner)")
        }

        OutlinedButton(
            onClick = { signOutUser(credentialManager, scope) },
            colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(50.dp)
                .testTag("sign_out_button")
        ) {
            Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = "Keluar akun")
            Spacer(Modifier.width(8.dp))
            Text("Keluar dari Akun Google")
        }
    }
}

@Composable
private fun SecurityBullet(title: String, status: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(Icons.Default.Shield, contentDescription = null, tint = Color(0xFF34D399), modifier = Modifier.size(16.dp))
            Text(title, style = MaterialTheme.typography.bodyMedium, color = Color(0xFFE2E8F0))
        }
        Text(status, style = MaterialTheme.typography.labelSmall, color = Color(0xFF34D399))
    }
}
