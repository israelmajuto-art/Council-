package com.example.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.MarkEmailRead
import androidx.compose.material.icons.filled.NotificationsNone
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.GlobalAnnouncement
import com.example.data.UserAccount
import com.example.data.UserNotification
import com.example.i18n.stringsFor
import com.example.ui.theme.CoralError
import com.example.ui.theme.EmeraldCredit

@Composable
fun NotificationsScreen(
    announcements: List<GlobalAnnouncement>,
    personalNotifications: List<UserNotification>,
    language: String,
    onMarkNotificationRead: (String) -> Unit
) {
    val strings = stringsFor(language)
    val isSw = language != "en"

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Text(
                text = if (isSw) "TAARIFA NA MATANGAZO" else "NOTIFICATIONS & ANNOUNCEMENTS",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.tertiary
            )
        }

        if (announcements.isEmpty() && personalNotifications.isEmpty()) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        Modifier.padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(Icons.Default.NotificationsNone, contentDescription = null, tint = MaterialTheme.colorScheme.tertiary)
                        Spacer(Modifier.height(8.dp))
                        Text(strings.emptyNotificationsTip, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        }

        if (personalNotifications.isNotEmpty()) {
            item {
                Text(
                    if (isSw) "Taarifa Zako Binafsi" else "Personal Alerts",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.secondary
                )
            }
            items(personalNotifications, key = { it.id }) { notif ->
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = if (notif.read) MaterialTheme.colorScheme.surface
                        else MaterialTheme.colorScheme.surfaceVariant
                    ),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { if (!notif.read) onMarkNotificationRead(notif.id) }
                ) {
                    Column(Modifier.padding(14.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(notif.title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                            if (!notif.read) {
                                Icon(
                                    Icons.Default.MarkEmailRead,
                                    contentDescription = if (isSw) "Soma" else "Mark read",
                                    tint = MaterialTheme.colorScheme.tertiary
                                )
                            }
                        }
                        Spacer(Modifier.height(4.dp))
                        Text(notif.body, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        }

        if (announcements.isNotEmpty()) {
            item {
                Text(
                    if (isSw) "Matangazo ya Mfumo" else "Global Announcements",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.tertiary
                )
            }
            items(announcements, key = { it.id }) { ann ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(Modifier.padding(14.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(Icons.Default.Campaign, contentDescription = null, tint = MaterialTheme.colorScheme.secondary)
                            Text(
                                text = ann.category.replace("_", " ").uppercase(),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.secondary
                            )
                        }
                        Spacer(Modifier.height(4.dp))
                        Text(ann.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        Spacer(Modifier.height(4.dp))
                        Text(ann.body, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

@Composable
fun ProfileScreen(
    account: UserAccount?,
    isAdmin: Boolean,
    language: String,
    onChangeLanguage: (String) -> Unit,
    onOpenAdminDashboard: () -> Unit,
    onSignOut: () -> Unit
) {
    val strings = stringsFor(language)
    val isSw = language != "en"

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = if (isSw) "WASIFU NA MIPANGILIO" else "PROFILE & SETTINGS",
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.tertiary
        )

        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(account?.username ?: "-", style = MaterialTheme.typography.titleLarge)
                if (!account?.email.isNullOrBlank()) {
                    Text(account?.email.orEmpty(), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Text(
                    "${if (isSw) "Hali" else "Status"}: ${account?.accountStatus ?: "active"}",
                    style = MaterialTheme.typography.labelMedium,
                    color = if (account?.accountStatus == "active") EmeraldCredit else CoralError
                )
                HorizontalDivider(Modifier.padding(vertical = 6.dp))
                Text(
                    if (isSw) {
                        "Mijadala: ${account?.totalDiscussions ?: 0} • Salio: ${account?.balance ?: 0} • Jumla Iliyopatikana: ${account?.totalEarned ?: 0}"
                    } else {
                        "Discussions: ${account?.totalDiscussions ?: 0} • Balance: ${account?.balance ?: 0} • Total Earned: ${account?.totalEarned ?: 0}"
                    },
                    style = MaterialTheme.typography.bodyMedium
                )
            }
        }

        Text(strings.languageLabel, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.secondary)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
            Button(
                onClick = { onChangeLanguage("sw") },
                enabled = language != "sw",
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("profile_lang_sw")
            ) { Text("Kiswahili") }

            Button(
                onClick = { onChangeLanguage("en") },
                enabled = language != "en",
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("profile_lang_en")
            ) { Text("English") }
        }

        if (isAdmin) {
            Button(
                onClick = onOpenAdminDashboard,
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondary),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("profile_open_admin_button")
            ) {
                Icon(Icons.Default.AdminPanelSettings, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(if (isSw) "Fungua Admin Dashboard" else "Open Admin Dashboard")
            }
        }

        Spacer(Modifier.weight(1f))

        Button(
            onClick = onSignOut,
            colors = ButtonDefaults.buttonColors(containerColor = CoralError),
            modifier = Modifier
                .fillMaxWidth()
                .height(50.dp)
                .testTag("profile_sign_out_button")
        ) {
            Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text(strings.signOutLabel)
        }
    }
}
