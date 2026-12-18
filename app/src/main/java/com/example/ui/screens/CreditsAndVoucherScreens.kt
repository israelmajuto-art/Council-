package com.example.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ConfirmationNumber
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.CreditTransaction
import com.example.data.UserAccount
import com.example.i18n.stringsFor
import com.example.ui.theme.CoralError
import com.example.ui.theme.EmeraldCredit

@Composable
fun CreditsScreen(
    account: UserAccount?,
    transactions: List<CreditTransaction>,
    language: String,
    onNavigateToVoucher: () -> Unit
) {
    val strings = stringsFor(language)
    val isSw = language != "en"
    val balance = account?.balance ?: 0L

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text(
                text = if (isSw) "MIKOPO NA MIAMALA" else "CREDITS & TRANSACTIONS",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.tertiary
            )
        }

        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(Modifier.padding(16.dp)) {
                    Text(strings.currentBalanceLabel, style = MaterialTheme.typography.bodyMedium)
                    Text(
                        "$balance ${strings.creditsUnit}",
                        style = MaterialTheme.typography.displayLarge,
                        color = EmeraldCredit
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        if (isSw) {
                            "Jumla Ulizopata: ${account?.totalEarned ?: 0} • Zilizotumika: ${account?.totalSpent ?: 0} • Vocha: ${account?.totalVoucherCredits ?: 0}"
                        } else {
                            "Total Earned: ${account?.totalEarned ?: 0} • Spent: ${account?.totalSpent ?: 0} • Vouchers: ${account?.totalVoucherCredits ?: 0}"
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(10.dp))
                    Button(
                        onClick = onNavigateToVoucher,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("credits_go_voucher_button")
                    ) {
                        Icon(Icons.Default.ConfirmationNumber, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text(strings.redeemVoucherTitle)
                    }
                }
            }
        }

        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Default.PlayCircle, contentDescription = null, tint = MaterialTheme.colorScheme.secondary)
                        Text(
                            if (isSw) "Matangazo ya Tuzo (Rewarded Ads)" else "Rewarded Video Ads",
                            style = MaterialTheme.typography.titleMedium
                        )
                    }
                    Text(
                        if (isSw) {
                            "Sheria: Tangazo 1 lililokamilika hutoa mkopo 1. Ili kuzuia udanganyifu, kipengele hiki kinahitaji kuunganisha Google AdMob App ID na Server-Side Verification (SSV) webhook kabla ya kufunguliwa kwa watumiaji."
                        } else {
                            "Rule: 1 completed ad grants 1 credit. Fraud-safe rewards require configuring your Google AdMob App ID and Server-Side Verification (SSV) callback before activation."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Default.PhoneAndroid, contentDescription = null, tint = MaterialTheme.colorScheme.tertiary)
                        Text(
                            if (isSw) "Ununuzi kwa Simu (M-Pesa / Airtel Money / Mixx by Yas)" else "Mobile Money Purchases (M-Pesa / Airtel Money / Mixx by Yas)",
                            style = MaterialTheme.typography.titleMedium
                        )
                    }
                    Text(
                        if (isSw) {
                            "Miundombinu iko tayari kupokea uthibitisho wa malipo kutoka kwa M-Pesa, Airtel Money, na Mixx by Yas. Mikopo huwekwa baada tu ya uthibitisho halali wa muamala kutoka kwa API ya mtoa huduma."
                        } else {
                            "Architecture ready for verified M-Pesa, Airtel Money, and Mixx by Yas payment webhooks. Credits are awarded strictly after verified payment confirmation."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        item {
            Text(
                text = if (isSw) "Historia ya Miamala" else "Credit Transaction Ledger",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.tertiary
            )
        }

        if (transactions.isEmpty()) {
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Info, contentDescription = null)
                    Text(if (isSw) "Hakuna miamala bado." else "No transactions yet.")
                }
            }
        } else {
            items(transactions, key = { it.id }) { tx ->
                val isPositive = tx.amount > 0
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(tx.reason, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                            Text(
                                "${tx.txType} • ${tx.balanceBefore} -> ${tx.balanceAfter}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text(
                            text = if (isPositive) "+${tx.amount}" else "${tx.amount}",
                            style = MaterialTheme.typography.titleMedium,
                            color = if (isPositive) EmeraldCredit else CoralError
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun RedeemVoucherScreen(
    currentBalance: Long,
    voucherStatus: String?,
    language: String,
    onRedeem: (String) -> Unit,
    onClearStatus: () -> Unit
) {
    val strings = stringsFor(language)
    val isSw = language != "en"
    var code by remember { mutableStateOf("") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text(
            text = strings.redeemVoucherTitle,
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.tertiary
        )

        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(Modifier.padding(16.dp)) {
                Text(strings.currentBalanceLabel, style = MaterialTheme.typography.bodyMedium)
                Text(
                    "$currentBalance ${strings.creditsUnit}",
                    style = MaterialTheme.typography.headlineSmall,
                    color = EmeraldCredit
                )
            }
        }

        OutlinedTextField(
            value = code,
            onValueChange = {
                code = it.uppercase()
                if (voucherStatus != null) onClearStatus()
            },
            label = { Text(strings.voucherCodeHint) },
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("voucher_code_input")
        )

        val isVerifying = voucherStatus == "Inahakiki vocha..." || voucherStatus == "Verifying voucher..."
        Button(
            onClick = { if (code.isNotBlank() && !isVerifying) onRedeem(code.trim()) },
            enabled = code.trim().length >= 4 && !isVerifying,
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .testTag("redeem_voucher_button")
        ) {
            Icon(Icons.Default.ConfirmationNumber, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text(strings.redeemButton)
        }

        voucherStatus?.let { msg ->
            val isSuccess = msg.startsWith("Hongera") || msg.startsWith("Success")
            val msgColor = when {
                isVerifying -> MaterialTheme.colorScheme.secondary
                isSuccess -> EmeraldCredit
                else -> CoralError
            }
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = msg,
                    style = MaterialTheme.typography.bodyLarge,
                    color = msgColor,
                    modifier = Modifier.padding(14.dp)
                )
            }
        }

        Text(
            text = if (isSw) {
                "Kila vocha inahakikiwa kwa usalama wa moja kwa moja kwenye seva. Vocha za matumizi ya mara moja haziwezi kutumika tena."
            } else {
                "Every voucher is atomically verified server-side. Single-use, expired, or deactivated vouchers are automatically rejected."
            },
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
