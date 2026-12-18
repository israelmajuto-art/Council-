package com.example.ui.screens

import android.content.Intent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.Discussion
import com.example.i18n.stringsFor
import com.example.ui.theme.EmeraldCredit

@Composable
fun DiscussionHistoryScreen(
    discussions: List<Discussion>,
    language: String,
    onOpenDiscussion: (Discussion) -> Unit,
    onToggleSave: (String, Boolean) -> Unit
) {
    val context = LocalContext.current
    val strings = stringsFor(language)
    val isSw = language != "en"

    var searchQuery by remember { mutableStateOf("") }
    var savedOnly by remember { mutableStateOf(false) }

    val filtered = discussions.filter { d ->
        val matchesText = d.title.contains(searchQuery, ignoreCase = true) ||
            d.originalTopic.contains(searchQuery, ignoreCase = true) ||
            (d.finalConclusion ?: "").contains(searchQuery, ignoreCase = true)
        val matchesSaved = !savedOnly || d.saved
        matchesText && matchesSaved
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(
            text = if (isSw) "HISTORIA NA RIPOTI ZA BARAZA" else "DISCUSSION HISTORY & REPORTS",
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.tertiary
        )

        OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
            placeholder = { Text(strings.searchHistoryHint) },
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("history_search_input")
        )

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
                selected = !savedOnly,
                onClick = { savedOnly = false },
                label = { Text(if (isSw) "Zote (${discussions.size})" else "All (${discussions.size})") }
            )
            FilterChip(
                selected = savedOnly,
                onClick = { savedOnly = true },
                label = { Text(if (isSw) "Zilizohifadhiwa" else "Saved") }
            )
        }

        if (filtered.isEmpty()) {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(Icons.Default.History, contentDescription = null, tint = MaterialTheme.colorScheme.tertiary)
                    Spacer(Modifier.height(8.dp))
                    Text(strings.emptyHistoryTip, style = MaterialTheme.typography.bodyMedium)
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(filtered, key = { it.id }) { disc ->
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onOpenDiscussion(disc) }
                    ) {
                        Column(Modifier.padding(14.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = disc.title,
                                    style = MaterialTheme.typography.titleMedium,
                                    modifier = Modifier.weight(1f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                IconButton(
                                    onClick = { onToggleSave(disc.id, disc.saved) }
                                ) {
                                    Icon(
                                        imageVector = if (disc.saved) Icons.Default.Bookmark else Icons.Default.BookmarkBorder,
                                        contentDescription = if (disc.saved) strings.savedLabel else strings.saveLabel,
                                        tint = if (disc.saved) EmeraldCredit else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            Text(
                                text = "${disc.complexityLevel.uppercase()} • ${disc.creditCost} ${strings.creditsUnit} • ${disc.status}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.secondary
                            )
                            if (!disc.finalConclusion.isNullOrBlank()) {
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    text = disc.finalConclusion,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 3,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Spacer(Modifier.height(6.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                TextButton(onClick = { onOpenDiscussion(disc) }) {
                                    Text(strings.openDiscussion)
                                }
                                TextButton(onClick = {
                                    val shareBody = buildString {
                                        appendLine("LUSUKA AI COUNCIL — REPORT")
                                        appendLine("Topic: ${disc.originalTopic}")
                                        appendLine("Models: ${disc.modelsUsed ?: "Gemini Council"}")
                                        appendLine()
                                        appendLine(disc.finalConclusion ?: disc.stageLabel)
                                    }
                                    val intent = Intent(Intent.ACTION_SEND).apply {
                                        type = "text/plain"
                                        putExtra(Intent.EXTRA_TEXT, shareBody)
                                    }
                                    context.startActivity(Intent.createChooser(intent, strings.shareReport))
                                }) {
                                    Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text(strings.shareReport)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
