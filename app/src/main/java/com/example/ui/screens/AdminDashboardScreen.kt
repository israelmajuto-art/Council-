package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.AdminAuditLog
import com.example.data.AdminUserFullDetail
import com.example.data.SystemSettings
import com.example.data.UiState
import com.example.data.UserAccount
import com.example.data.Voucher
import com.example.ui.theme.AmberCost
import com.example.ui.theme.CoralError
import com.example.ui.theme.EmeraldCredit

@Composable
fun AdminDashboardScreen(
    usersState: UiState<List<UserAccount>>,
    vouchers: List<Voucher>,
    auditLogs: List<AdminAuditLog>,
    settings: SystemSettings,
    selectedUserDetail: UiState<AdminUserFullDetail>?,
    feedbackMessage: String?,
    onClearFeedback: () -> Unit,
    onSelectUser: (String) -> Unit,
    onCloseUserDetail: () -> Unit,
    onAdjustCredits: (userId: String, delta: Long, reason: String) -> Unit,
    onSetUserStatus: (userId: String, newStatus: String, reason: String) -> Unit,
    onSendPersonalNotification: (userId: String, category: String, title: String, body: String) -> Unit,
    onGenerateVouchers: (customCode: String?, credits: Long, maxUses: Long, count: Int, expiryDays: Int?, batch: String?) -> Unit,
    onToggleVoucherActive: (code: String, currentActive: Boolean) -> Unit,
    onSendGlobalAnnouncement: (category: String, title: String, body: String) -> Unit,
    onSaveSettings: (SystemSettings) -> Unit
) {
    var selectedTab by remember { mutableIntStateOf(0) } // 0=Users, 1=Vouchers, 2=Announcements, 3=Overview/Settings

    if (selectedUserDetail != null) {
        BackHandler { onCloseUserDetail() }
        AdminUserDetailView(
            detailState = selectedUserDetail,
            feedbackMessage = feedbackMessage,
            onClearFeedback = onClearFeedback,
            onBack = onCloseUserDetail,
            onAdjustCredits = onAdjustCredits,
            onSetUserStatus = onSetUserStatus,
            onSendPersonalNotification = onSendPersonalNotification
        )
        return
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(
            text = "ADMIN DASHBOARD — LUSUKA AI",
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.tertiary
        )

        feedbackMessage?.let { msg ->
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(msg, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                    TextButton(onClick = onClearFeedback) { Text("OK") }
                }
            }
        }

        ScrollableTabRow(selectedTabIndex = selectedTab, containerColor = MaterialTheme.colorScheme.surface) {
            Tab(selected = selectedTab == 0, onClick = { selectedTab = 0 }, text = { Text("Watumiaji") })
            Tab(selected = selectedTab == 1, onClick = { selectedTab = 1 }, text = { Text("Vocha") })
            Tab(selected = selectedTab == 2, onClick = { selectedTab = 2 }, text = { Text("Matangazo") })
            Tab(selected = selectedTab == 3, onClick = { selectedTab = 3 }, text = { Text("Mfumo & Audit") })
        }

        when (selectedTab) {
            0 -> AdminUsersTab(usersState = usersState, onSelectUser = onSelectUser)
            1 -> AdminVouchersTab(
                vouchers = vouchers,
                onGenerateVouchers = onGenerateVouchers,
                onToggleVoucherActive = onToggleVoucherActive
            )
            2 -> AdminAnnouncementsTab(onSendGlobalAnnouncement = onSendGlobalAnnouncement)
            3 -> AdminSystemAndAuditTab(
                usersState = usersState,
                auditLogs = auditLogs,
                settings = settings,
                onSaveSettings = onSaveSettings
            )
        }
    }
}

@Composable
private fun AdminUsersTab(
    usersState: UiState<List<UserAccount>>,
    onSelectUser: (String) -> Unit
) {
    var search by remember { mutableStateOf("") }
    var statusFilter by remember { mutableStateOf("all") }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxSize()) {
        Text(
            "USER MANAGEMENT AND ACTIVITY MONITORING",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.secondary
        )

        OutlinedTextField(
            value = search,
            onValueChange = { search = it },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
            placeholder = { Text("Tafuta ID, Username, au Email...") },
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("admin_user_search")
        )

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("all" to "Wote", "active" to "Hai", "suspended" to "Waliosimamishwa").forEach { (key, label) ->
                FilterChip(
                    selected = statusFilter == key,
                    onClick = { statusFilter = key },
                    label = { Text(label) }
                )
            }
        }

        when (usersState) {
            UiState.Loading -> CircularProgressIndicator()
            is UiState.Error -> Text(usersState.message, color = CoralError)
            is UiState.Success -> {
                val filtered = usersState.data.filter { u ->
                    val matchSearch = u.username.contains(search, true) ||
                        u.email.contains(search, true) ||
                        u.userId.contains(search, true)
                    val matchStatus = statusFilter == "all" || u.accountStatus == statusFilter
                    matchSearch && matchStatus
                }
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(filtered, key = { it.userId }) { user ->
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onSelectUser(user.userId) }
                        ) {
                            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(user.username, style = MaterialTheme.typography.titleMedium)
                                    Text(
                                        "${user.balance} cr • ${user.accountStatus}",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (user.accountStatus == "active") EmeraldCredit else CoralError
                                    )
                                }
                                Text(
                                    "ID: ${user.userId.take(12)}... | ${user.email.ifBlank { "No email" }}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    "Mijadala: ${user.totalDiscussions} | Pata: ${user.totalEarned} | Tumia: ${user.totalSpent} | Vocha: ${user.totalVoucherCredits} | Ads: ${user.totalAdCredits} | Nunua: ${user.totalPurchasedCredits}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AdminUserDetailView(
    detailState: UiState<AdminUserFullDetail>,
    feedbackMessage: String?,
    onClearFeedback: () -> Unit,
    onBack: () -> Unit,
    onAdjustCredits: (userId: String, delta: Long, reason: String) -> Unit,
    onSetUserStatus: (userId: String, newStatus: String, reason: String) -> Unit,
    onSendPersonalNotification: (userId: String, category: String, title: String, body: String) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
            }
            Text("INDIVIDUAL USER PROFILE", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.tertiary)
        }

        feedbackMessage?.let {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                Row(Modifier.fillMaxWidth().padding(10.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(it, modifier = Modifier.weight(1f))
                    TextButton(onClick = onClearFeedback) { Text("OK") }
                }
            }
        }

        when (detailState) {
            UiState.Loading -> CircularProgressIndicator()
            is UiState.Error -> Text(detailState.message, color = CoralError)
            is UiState.Success -> {
                val detail = detailState.data
                val u = detail.account
                var deltaText by remember { mutableStateOf("10") }
                var reasonText by remember { mutableStateOf("") }
                var statusReason by remember { mutableStateOf("") }
                var notifTitle by remember { mutableStateOf("") }
                var notifBody by remember { mutableStateOf("") }

                LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    item {
                        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), modifier = Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(u.username, style = MaterialTheme.typography.titleLarge)
                                Text("UID: ${u.userId}", style = MaterialTheme.typography.labelSmall)
                                Text("Email: ${u.email.ifBlank { "-" }}", style = MaterialTheme.typography.bodyMedium)
                                Text("Hali: ${u.accountStatus} | Lugha: ${u.preferredLanguage}", style = MaterialTheme.typography.bodyMedium)
                                Text("Salio la Sasa: ${u.balance} | Jumla Mijadala: ${u.totalDiscussions} | Iliyoshindikana: ${detail.failedDiscussions.size}", color = EmeraldCredit)
                                Text("Usajili: ${u.createdAt?.toDate() ?: "-"} | Mwisho Kuingia: ${u.lastLoginAt?.toDate() ?: "-"}", style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }

                    // Admin Actions: Add/Reduce Credits, Suspend/Reactivate, Send Personal Alert
                    item {
                        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant), modifier = Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("Hatua za Admin (Audit Logged)", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.secondary)
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedTextField(
                                        value = deltaText,
                                        onValueChange = { deltaText = it },
                                        label = { Text("+/- Mikopo") },
                                        singleLine = true,
                                        modifier = Modifier.weight(1f)
                                    )
                                    OutlinedTextField(
                                        value = reasonText,
                                        onValueChange = { reasonText = it },
                                        label = { Text("Sababu (Lazima)") },
                                        singleLine = true,
                                        modifier = Modifier.weight(2f)
                                    )
                                }
                                Button(
                                    onClick = {
                                        val d = deltaText.toLongOrNull() ?: 0L
                                        if (d != 0L && reasonText.trim().length >= 3) {
                                            onAdjustCredits(u.userId, d, reasonText)
                                            reasonText = ""
                                        }
                                    },
                                    enabled = (deltaText.toLongOrNull() ?: 0L) != 0L && reasonText.trim().length >= 3,
                                    modifier = Modifier.fillMaxWidth().height(48.dp)
                                ) { Text("Badilisha Mikopo") }

                                HorizontalDivider()
                                OutlinedTextField(
                                    value = statusReason,
                                    onValueChange = { statusReason = it },
                                    label = { Text("Sababu ya Kusimamisha / Kufufua Akaunti") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                val nextStatus = if (u.accountStatus == "active") "suspended" else "active"
                                OutlinedButton(
                                    onClick = {
                                        if (statusReason.trim().length >= 3) {
                                            onSetUserStatus(u.userId, nextStatus, statusReason)
                                            statusReason = ""
                                        }
                                    },
                                    enabled = statusReason.trim().length >= 3,
                                    modifier = Modifier.fillMaxWidth().height(48.dp)
                                ) {
                                    Text(if (nextStatus == "suspended") "Simamisha Akaunti" else "Fufua Akaunti")
                                }

                                HorizontalDivider()
                                OutlinedTextField(value = notifTitle, onValueChange = { notifTitle = it }, label = { Text("Kichwa cha Taarifa Binafsi") }, modifier = Modifier.fillMaxWidth())
                                OutlinedTextField(value = notifBody, onValueChange = { notifBody = it }, label = { Text("Ujumbe kwa Mtumiaji") }, modifier = Modifier.fillMaxWidth())
                                OutlinedButton(
                                    onClick = {
                                        if (notifTitle.isNotBlank() && notifBody.isNotBlank()) {
                                            onSendPersonalNotification(u.userId, "personal_alert", notifTitle, notifBody)
                                            notifTitle = ""
                                            notifBody = ""
                                        }
                                    },
                                    modifier = Modifier.fillMaxWidth().height(48.dp)
                                ) { Text("Tuma Taarifa Binafsi") }
                            }
                        }
                    }

                    // Chronological Activity Timeline
                    item {
                        Text("INDIVIDUAL ACTIVITY TIMELINE (${detail.activityLogs.size})", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.tertiary)
                    }
                    items(detail.activityLogs, key = { it.id }) { log ->
                        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), modifier = Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(10.dp)) {
                                Text(log.description, style = MaterialTheme.typography.bodyMedium)
                                Text("${log.createdAt?.toDate() ?: "-"} • ${log.status}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }

                    // Discussions History
                    item {
                        Text("Mijadala ya Mtumiaji (${detail.discussions.size})", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.tertiary)
                    }
                    items(detail.discussions, key = { it.id }) { d ->
                        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), modifier = Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(10.dp)) {
                                Text(d.originalTopic, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                                Text("Models: ${d.modelsUsed ?: "-"} | Gharama: ${d.creditCost} | Hali: ${d.status}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AdminVouchersTab(
    vouchers: List<Voucher>,
    onGenerateVouchers: (customCode: String?, credits: Long, maxUses: Long, count: Int, expiryDays: Int?, batch: String?) -> Unit,
    onToggleVoucherActive: (code: String, currentActive: Boolean) -> Unit
) {
    val clipboard = LocalClipboardManager.current
    var customCode by remember { mutableStateOf("") }
    var creditsStr by remember { mutableStateOf("20") }
    var maxUsesStr by remember { mutableStateOf("1") }
    var countStr by remember { mutableStateOf("1") }
    var expiryDaysStr by remember { mutableStateOf("30") }
    var batchName by remember { mutableStateOf("") }

    LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant), modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("VOUCHER MANAGEMENT", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.tertiary)
                    OutlinedTextField(
                        value = customCode,
                        onValueChange = { customCode = it.uppercase() },
                        label = { Text("Msimbo Maalum (Acha wazi kwa Auto: LUSUKA-XXXX-XXXX)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(value = creditsStr, onValueChange = { creditsStr = it }, label = { Text("Mikopo") }, modifier = Modifier.weight(1f))
                        OutlinedTextField(value = maxUsesStr, onValueChange = { maxUsesStr = it }, label = { Text("Max Uses") }, modifier = Modifier.weight(1f))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(value = countStr, onValueChange = { countStr = it }, label = { Text("Idadi (Bulk)") }, modifier = Modifier.weight(1f))
                        OutlinedTextField(value = expiryDaysStr, onValueChange = { expiryDaysStr = it }, label = { Text("Siku za Kuisha") }, modifier = Modifier.weight(1f))
                    }
                    OutlinedTextField(value = batchName, onValueChange = { batchName = it }, label = { Text("Jina la Kundi / Batch (Hiari)") }, modifier = Modifier.fillMaxWidth())
                    Button(
                        onClick = {
                            onGenerateVouchers(
                                customCode.ifBlank { null },
                                creditsStr.toLongOrNull() ?: 20L,
                                maxUsesStr.toLongOrNull() ?: 1L,
                                countStr.toIntOrNull() ?: 1,
                                expiryDaysStr.toIntOrNull(),
                                batchName.ifBlank { null }
                            )
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("admin_generate_voucher_button")
                    ) { Text("Tengeneza Vocha") }
                }
            }
        }

        items(vouchers, key = { it.code }) { v ->
            val isExhausted = v.currentRedemptions >= v.maxRedemptions
            val statusLabel = when {
                isExhausted -> "Imejaa"
                v.active -> "Active"
                else -> "Imezimwa"
            }
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(v.code, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.tertiary)
                        Text(
                            "${v.creditsValue} mikopo • Imetumika ${v.currentRedemptions}/${v.maxRedemptions} • $statusLabel",
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (isExhausted || !v.active) CoralError else EmeraldCredit
                        )
                    }
                    IconButton(onClick = { clipboard.setText(AnnotatedString(v.code)) }) {
                        Icon(Icons.Default.ContentCopy, contentDescription = "Copy voucher")
                    }
                    if (!isExhausted) {
                        TextButton(onClick = { onToggleVoucherActive(v.code, v.active) }) {
                            Text(if (v.active) "Zima" else "Washa")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AdminAnnouncementsTab(
    onSendGlobalAnnouncement: (category: String, title: String, body: String) -> Unit
) {
    val categories = listOf(
        "system_updates" to "System Updates",
        "maintenance" to "Maintenance",
        "new_features" to "New Features",
        "important_information" to "Important Info",
        "promotions" to "Promotions"
    )
    var selectedCategory by remember { mutableStateOf("important_information") }
    var title by remember { mutableStateOf("") }
    var body by remember { mutableStateOf("") }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("GLOBAL ADMIN ANNOUNCEMENTS", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.tertiary)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
            categories.take(3).forEach { (key, label) ->
                FilterChip(selected = selectedCategory == key, onClick = { selectedCategory = key }, label = { Text(label) })
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
            categories.drop(3).forEach { (key, label) ->
                FilterChip(selected = selectedCategory == key, onClick = { selectedCategory = key }, label = { Text(label) })
            }
        }
        OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Kichwa cha Tangazo") }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(value = body, onValueChange = { body = it }, label = { Text("Ujumbe kwa Watumiaji Wote") }, minLines = 3, modifier = Modifier.fillMaxWidth())
        Button(
            onClick = {
                if (title.isNotBlank() && body.isNotBlank()) {
                    onSendGlobalAnnouncement(selectedCategory, title, body)
                    title = ""
                    body = ""
                }
            },
            enabled = title.isNotBlank() && body.isNotBlank(),
            modifier = Modifier
                .fillMaxWidth()
                .height(50.dp)
                .testTag("admin_send_announcement_button")
        ) { Text("Tuma Tangazo kwa Watumiaji Wote") }
    }
}

@Composable
private fun AdminSystemAndAuditTab(
    usersState: UiState<List<UserAccount>>,
    auditLogs: List<AdminAuditLog>,
    settings: SystemSettings,
    onSaveSettings: (SystemSettings) -> Unit
) {
    val users = (usersState as? UiState.Success)?.data.orEmpty()
    val activeCount = users.count { it.accountStatus == "active" }
    val totalDisc = users.sumOf { it.totalDiscussions }

    var simpleStr by remember(settings) { mutableStateOf(settings.simpleCost.toString()) }
    var moderateStr by remember(settings) { mutableStateOf(settings.moderateCost.toString()) }
    var complexStr by remember(settings) { mutableStateOf(settings.complexCost.toString()) }
    var primaryAi by remember(settings) { mutableStateOf(settings.geminiPrimaryEnabled) }
    var fallbackAi by remember(settings) { mutableStateOf(settings.geminiLiteFallbackEnabled) }

    LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant), modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Takwimu za Mfumo", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.tertiary)
                    Text("Watumiaji Wote: ${users.size} (Hai: $activeCount | Waliosimamishwa: ${users.size - activeCount})")
                    Text("Jumla ya Mijadala ya Baraza: $totalDisc")
                    Text("AI Models: gemini-4-hydrogen, gemini-3.8-flash, gemini-3.5-flash-lite")
                }
            }
        }

        item {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Gharama za Mikopo & AI Providers", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.secondary)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(value = simpleStr, onValueChange = { simpleStr = it }, label = { Text("Simple") }, modifier = Modifier.weight(1f))
                        OutlinedTextField(value = moderateStr, onValueChange = { moderateStr = it }, label = { Text("Moderate") }, modifier = Modifier.weight(1f))
                        OutlinedTextField(value = complexStr, onValueChange = { complexStr = it }, label = { Text("Complex") }, modifier = Modifier.weight(1f))
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                        Text("Gemini 4 Hydrogen / 3.8 Flash")
                        Switch(checked = primaryAi, onCheckedChange = { primaryAi = it })
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                        Text("Gemini 3.5 Flash-Lite Fallback")
                        Switch(checked = fallbackAi, onCheckedChange = { fallbackAi = it })
                    }
                    Button(
                        onClick = {
                            onSaveSettings(
                                settings.copy(
                                    simpleCost = simpleStr.toLongOrNull() ?: 3L,
                                    moderateCost = moderateStr.toLongOrNull() ?: 4L,
                                    complexCost = complexStr.toLongOrNull() ?: 5L,
                                    geminiPrimaryEnabled = primaryAi,
                                    geminiLiteFallbackEnabled = fallbackAi
                                )
                            )
                        },
                        modifier = Modifier.fillMaxWidth().height(48.dp)
                    ) { Text("Hifadhi Mipangilio") }
                }
            }
        }

        item {
            Text("ADMIN AUDIT LOGS (IMMUTABLE)", style = MaterialTheme.typography.titleMedium, color = AmberCost)
        }
        items(auditLogs, key = { it.id }) { log ->
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(10.dp)) {
                    Text("${log.action} • ${log.reason}", style = MaterialTheme.typography.bodyMedium)
                    Text("Admin: ${log.adminEmail ?: log.adminUserId} • ${log.createdAt?.toDate() ?: "-"}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}
