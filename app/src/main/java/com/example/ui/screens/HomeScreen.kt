package com.example.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ConfirmationNumber
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Toll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.Discussion
import com.example.data.DiscussionComplexity
import com.example.data.SystemSettings
import com.example.data.UserAccount
import com.example.i18n.stringsFor
import com.example.ui.theme.AmberCost
import com.example.ui.theme.EmeraldCredit

@Composable
fun HomeScreen(
    account: UserAccount?,
    recentDiscussions: List<Discussion>,
    settings: SystemSettings,
    unreadNotificationsCount: Int,
    language: String,
    onOpenCouncil: () -> Unit,
    onOpenCredits: () -> Unit,
    onOpenVoucher: () -> Unit,
    onOpenNotifications: () -> Unit,
    onOpenProfile: () -> Unit,
    onOpenDiscussion: (Discussion) -> Unit
) {
    val strings = stringsFor(language)
    val isSw = language != "en"
    val balance = account?.balance ?: 0L

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        contentPadding = PaddingValues(top = 12.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
            ) {
                Image(
                    painter = painterResource(id = R.drawable.img_council_chamber_1797578973305),
                    contentDescription = strings.brandTitle,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(175.dp)
                )
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .background(
                            Brush.verticalGradient(
                                listOf(Color(0x55070B14), Color(0xEE070B14))
                            )
                        )
                )
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(16.dp)
                ) {
                    Text(
                        text = strings.brandTitle,
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.tertiary,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = strings.tagline,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.secondary
                    )
                    Spacer(Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = strings.currentBalanceLabel,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = "$balance ${strings.creditsUnit}",
                                style = MaterialTheme.typography.headlineSmall,
                                color = EmeraldCredit,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        if (account != null && account.accountStatus == "suspended") {
                            AssistChip(
                                onClick = onOpenProfile,
                                label = { Text(if (isSw) "Akaunti Imesimamishwa" else "Suspended") },
                                colors = AssistChipDefaults.assistChipColors(labelColor = MaterialTheme.colorScheme.error)
                            )
                        }
                    }
                }
            }
        }

        item {
            Button(
                onClick = onOpenCouncil,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .testTag("home_start_council_button")
            ) {
                Icon(Icons.Default.Groups, contentDescription = null)
                Spacer(Modifier.width(10.dp))
                Text(strings.startDiscussionCta, style = MaterialTheme.typography.titleMedium)
            }
        }

        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                QuickActionCard(
                    title = strings.navCredits,
                    subtitle = "$balance ${strings.creditsUnit}",
                    icon = Icons.Default.Toll,
                    modifier = Modifier.weight(1f).testTag("home_credits_card"),
                    onClick = onOpenCredits
                )
                QuickActionCard(
                    title = strings.navVoucher,
                    subtitle = if (isSw) "Ingiza msimbo" else "Enter code",
                    icon = Icons.Default.ConfirmationNumber,
                    modifier = Modifier.weight(1f).testTag("home_voucher_card"),
                    onClick = onOpenVoucher
                )
            }
        }

        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                QuickActionCard(
                    title = strings.navNotifications,
                    subtitle = if (unreadNotificationsCount > 0) {
                        if (isSw) "$unreadNotificationsCount mpya" else "$unreadNotificationsCount unread"
                    } else {
                        if (isSw) "Matangazo" else "Announcements"
                    },
                    icon = Icons.Default.Notifications,
                    modifier = Modifier.weight(1f).testTag("home_notifications_card"),
                    onClick = onOpenNotifications
                )
                QuickActionCard(
                    title = strings.navProfile,
                    subtitle = account?.username?.ifBlank { "Profile" } ?: "Profile",
                    icon = Icons.Default.Person,
                    modifier = Modifier.weight(1f).testTag("home_profile_card"),
                    onClick = onOpenProfile
                )
            }
        }

        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = if (isSw) "Viwango vya Gharama za Baraza" else "Council Discussion Credit Rates",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.secondary
                    )
                    val rates = listOf(
                        DiscussionComplexity.SIMPLE to settings.simpleCost,
                        DiscussionComplexity.MODERATE to settings.moderateCost,
                        DiscussionComplexity.COMPLEX to settings.complexCost,
                        DiscussionComplexity.ADVANCED to settings.advancedCost,
                        DiscussionComplexity.VERY_ADVANCED to settings.veryAdvancedCost
                    )
                    rates.forEach { (level, cost) ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(level.label(language), style = MaterialTheme.typography.bodyMedium)
                            Text(
                                "$cost ${strings.creditsUnit}",
                                style = MaterialTheme.typography.labelMedium,
                                color = AmberCost
                            )
                        }
                    }
                }
            }
        }

        item {
            Text(
                text = if (isSw) "Mijadala ya Hivi Karibuni" else "Recent Discussions",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.tertiary
            )
        }

        if (recentDiscussions.isEmpty()) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(Icons.Default.Forum, contentDescription = null, tint = MaterialTheme.colorScheme.tertiary)
                        Text(strings.emptyHistoryTip, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        } else {
            items(recentDiscussions.take(4), key = { it.id }) { disc ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onOpenDiscussion(disc) }
                ) {
                    Column(Modifier.padding(14.dp)) {
                        Text(
                            text = disc.title,
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "${disc.stageLabel} • ${disc.creditCost} ${strings.creditsUnit} • ${disc.status}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun QuickActionCard(
    title: String,
    subtitle: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        shape = RoundedCornerShape(16.dp),
        modifier = modifier.clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(icon, contentDescription = title, tint = MaterialTheme.colorScheme.primary)
            Column {
                Text(title, style = MaterialTheme.typography.titleMedium, maxLines = 1)
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
