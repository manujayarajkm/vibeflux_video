package com.manujayaraj.vibeflux.feature.video.ui.components

import android.content.res.Configuration
import androidx.compose.animation.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.manujayaraj.vibeflux.feature.video.data.subtitle.OnlineSubtitle
import com.manujayaraj.vibeflux.util.NetworkUtils
import com.manujayaraj.vibeflux.ui.components.VibeBadge
import com.manujayaraj.vibeflux.ui.components.VibeGlassCard
import com.manujayaraj.vibeflux.ui.theme.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OnlineSubtitleSearchDialog(
    initialQuery: String,
    results: List<OnlineSubtitle>,
    isSearching: Boolean,
    onDismiss: () -> Unit,
    onSearch: (String, String) -> Unit,
    onDownload: (OnlineSubtitle, () -> Unit) -> Unit
) {
    var query by remember { mutableStateOf(initialQuery) }
    var selectedLanguage by remember { mutableStateOf("en") }
    var expanded by remember { mutableStateOf(false) }

    val languages = mapOf(
        "en" to "English",
        "es" to "Spanish",
        "fr" to "French",
        "hi" to "Hindi",
        "de" to "German",
        "it" to "Italian",
        "pt" to "Portuguese",
        "all" to "All"
    )

    val context = androidx.compose.ui.platform.LocalContext.current
    val isOnline = remember { NetworkUtils.isOnline(context) }
    val configuration = LocalConfiguration.current
    val isLandscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    LaunchedEffect(Unit) {
        if (initialQuery.isNotBlank() && results.isEmpty()) {
            onSearch(initialQuery, selectedLanguage)
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        sheetMaxWidth = if (isLandscape) 720.dp else BottomSheetDefaults.SheetMaxWidth,
        containerColor = ObsidianSurface,
        shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
        dragHandle = null
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .then(
                    if (isLandscape) {
                        Modifier.widthIn(max = 720.dp).fillMaxHeight(0.92f)
                    } else {
                        Modifier.fillMaxHeight(0.85f)
                    }
                )
                .border(
                    width = 1.dp,
                    color = ObsidianOutline,
                    shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp)
                )
                .padding(16.dp)
        ) {
                // Header
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onDismiss, modifier = Modifier.size(28.dp)) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close", tint = TextPrimary, modifier = Modifier.size(18.dp))
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        "Online Subtitle Search",
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary,
                        fontWeight = FontWeight.Bold
                    )
                }

                // Search Controls
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        modifier = Modifier.weight(1f),
                        placeholder = { Text("Search title (e.g. Inception)...", color = TextTertiary) },
                        shape = RoundedCornerShape(12.dp),
                        singleLine = true,
                        keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                            imeAction = androidx.compose.ui.text.input.ImeAction.Search
                        ),
                        keyboardActions = androidx.compose.foundation.text.KeyboardActions(
                            onSearch = { onSearch(query, selectedLanguage) }
                        ),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = AccentCyan,
                            unfocusedBorderColor = GlassStroke,
                            focusedTextColor = TextPrimary,
                            unfocusedTextColor = TextPrimary
                        ),
                        trailingIcon = {
                            IconButton(onClick = { onSearch(query, selectedLanguage) }) {
                                Icon(Icons.Rounded.Search, contentDescription = "Search", tint = AccentCyan)
                            }
                        }
                    )
                    
                    Spacer(modifier = Modifier.width(8.dp))

                    Box {
                        Surface(
                            onClick = { expanded = true },
                            color = GlassCardBg,
                            shape = RoundedCornerShape(12.dp),
                            border = androidx.compose.foundation.BorderStroke(1.dp, GlassStroke),
                            modifier = Modifier.height(56.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(languages[selectedLanguage] ?: "EN", color = AccentCyan, fontWeight = FontWeight.Bold)
                                Icon(Icons.Rounded.ArrowDropDown, contentDescription = null, tint = AccentCyan)
                            }
                        }
                        DropdownMenu(
                            expanded = expanded,
                            onDismissRequest = { expanded = false },
                            modifier = Modifier.background(GlassSheetBg)
                        ) {
                            languages.forEach { (code, name) ->
                                DropdownMenuItem(
                                    text = { Text(name, color = TextPrimary) },
                                    onClick = {
                                        selectedLanguage = code
                                        expanded = false
                                        if (query.isNotBlank()) {
                                            onSearch(query, code)
                                        }
                                    }
                                )
                            }
                        }
                    }
                }

                // Results Container
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                ) {
                    if (!isOnline) {
                        OfflineBanner()
                    } else if (isSearching) {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(color = AccentCyan, strokeWidth = 3.dp)
                        }
                    } else if (results.isEmpty()) {
                        EmptySearchResults()
                    } else {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(results) { subtitle ->
                                OnlineSubtitleItem(
                                    subtitle = subtitle,
                                    onDownload = { onSuccess ->
                                        onDownload(subtitle, onSuccess)
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
}

@Composable
fun OfflineBanner() {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(Icons.Rounded.CloudOff, contentDescription = null, tint = AccentRed, modifier = Modifier.size(64.dp))
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            "No Internet Connection",
            style = MaterialTheme.typography.titleMedium,
            color = TextPrimary,
            textAlign = TextAlign.Center
        )
        Text(
            "Please check your network to search subtitles online.",
            style = MaterialTheme.typography.bodySmall,
            color = TextSecondary,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
fun OnlineSubtitleItem(
    subtitle: OnlineSubtitle,
    onDownload: (() -> Unit) -> Unit
) {
    var isDownloading by remember { mutableStateOf(false) }
    var isDownloaded by remember { mutableStateOf(false) }

    VibeGlassCard(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = subtitle.title,
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextPrimary,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(4.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    VibeBadge(text = subtitle.provider, containerColor = AccentPurpleDim, contentColor = AccentPurple)
                    Spacer(modifier = Modifier.width(8.dp))
                    VibeBadge(text = subtitle.language.uppercase(), containerColor = AccentCyanDim, contentColor = AccentCyan)
                    if (subtitle.hearingImpaired) {
                        Spacer(modifier = Modifier.width(8.dp))
                        Icon(Icons.Rounded.Hearing, contentDescription = "Hearing Impaired", tint = TextTertiary, modifier = Modifier.size(14.dp))
                    }
                }
            }

            IconButton(
                onClick = { 
                    isDownloading = true
                    onDownload {
                        isDownloading = false
                        isDownloaded = true
                    }
                },
                enabled = !isDownloading && !isDownloaded
            ) {
                if (isDownloading) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(24.dp),
                        color = AccentCyan,
                        strokeWidth = 2.dp
                    )
                } else if (isDownloaded) {
                    Icon(Icons.Rounded.Check, contentDescription = "Applied", tint = AccentCyan)
                } else {
                    Icon(Icons.Rounded.Download, contentDescription = "Download", tint = AccentCyan)
                }
            }
        }
    }
}

@Composable
fun EmptySearchResults() {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text("😔", fontSize = 48.sp)
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            "No subtitles found",
            style = MaterialTheme.typography.titleMedium,
            color = TextPrimary,
            textAlign = TextAlign.Center
        )
        Text(
            "Try tweaking the search keywords or changing the language.",
            style = MaterialTheme.typography.bodySmall,
            color = TextSecondary,
            textAlign = TextAlign.Center
        )
    }
}

private fun Modifier.padding(padding: PaddingValues): Modifier {
    return this.padding(padding)
}
