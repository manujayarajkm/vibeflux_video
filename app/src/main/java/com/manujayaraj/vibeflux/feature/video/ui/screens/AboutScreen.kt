package com.manujayaraj.vibeflux.feature.video.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.manujayaraj.vibeflux.BuildConfig
import com.manujayaraj.vibeflux.R
import com.manujayaraj.vibeflux.ui.theme.*

private data class OpenSourceLicenseItem(
    val name: String,
    val license: String,
    val url: String
)

@Composable
fun AboutScreen(
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val uriHandler = LocalUriHandler.current
    val githubUrl = stringResource(R.string.github_repo_url)
    var licensesExpanded by remember { mutableStateOf(false) }

    val licenses = remember {
        listOf(
            OpenSourceLicenseItem("Jetpack Compose & Material 3", "Apache 2.0", "https://developer.android.com/jetpack/compose"),
            OpenSourceLicenseItem("AndroidX Media3 / ExoPlayer", "Apache 2.0", "https://github.com/androidx/media"),
            OpenSourceLicenseItem("NextLib & FFmpeg", "LGPL-2.1+", "https://github.com/anilbeesetti/nextlib"),
            OpenSourceLicenseItem("AndroidX Room", "Apache 2.0", "https://developer.android.com/jetpack/androidx/releases/room"),
            OpenSourceLicenseItem("AndroidX DataStore", "Apache 2.0", "https://developer.android.com/topic/libraries/architecture/datastore"),
            OpenSourceLicenseItem("Coil", "Apache 2.0", "https://coil-kt.github.io/coil/"),
            OpenSourceLicenseItem("OkHttp", "Apache 2.0", "https://square.github.io/okhttp/"),
            OpenSourceLicenseItem("Kotlinx Coroutines", "Apache 2.0", "https://github.com/Kotlin/kotlinx.coroutines")
        )
    }

    ObsidianBackground {
        Scaffold(
            containerColor = Color.Transparent,
            topBar = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFF040A0E).copy(alpha = 0.92f))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .statusBarsPadding()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = onBackClick, modifier = Modifier.size(36.dp)) {
                            Icon(
                                Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = "Back",
                                tint = Color(0xFFF1F5F9)
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "About",
                            color = Color(0xFFF1F5F9),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    HorizontalDivider(color = Color(0xFF1E2C33), thickness = 1.dp)
                }
            }
        ) { padding ->
            LazyColumn(
                modifier = modifier
                    .padding(padding)
                    .fillMaxSize()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // Card 1: About & Developer
                item {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = ObsidianSurface,
                        border = BorderStroke(1.dp, ObsidianOutline),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(76.dp)
                                    .shadow(
                                        elevation = 16.dp,
                                        shape = RoundedCornerShape(20.dp),
                                        ambientColor = Color(0xFF06B6D4),
                                        spotColor = Color(0xFF06B6D4)
                                    )
                                    .clip(RoundedCornerShape(20.dp))
                                    .background(Color(0xFF0D1519))
                                    .border(1.dp, Color(0xFF06B6D4).copy(alpha = 0.6f), RoundedCornerShape(20.dp)),
                                contentAlignment = Alignment.Center
                            ) {
                                Image(
                                    painter = painterResource(R.drawable.ic_launcher_foreground),
                                    contentDescription = "VibeFlux Logo",
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .scale(1.45f)
                                )
                            }

                            Spacer(modifier = Modifier.height(14.dp))

                            Text(
                                text = "VibeFlux Video v${BuildConfig.VERSION_NAME}",
                                color = ObsidianOnSurface,
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold
                            )

                            Spacer(modifier = Modifier.height(6.dp))

                            Text(
                                text = "High-performance Android video player powered by Media3 & NextLib FFmpeg.",
                                color = ObsidianOnSurfaceVariant,
                                style = MaterialTheme.typography.bodySmall
                            )

                            Spacer(modifier = Modifier.height(10.dp))

                            Text(
                                text = "Developed by Manu Jayaraj",
                                color = ObsidianPrimary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold
                            )

                            Spacer(modifier = Modifier.height(16.dp))

                            Surface(
                                onClick = { uriHandler.openUri(githubUrl) },
                                shape = RoundedCornerShape(50),
                                color = ObsidianPrimaryContainer,
                                border = BorderStroke(1.dp, ObsidianPrimary)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 9.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        Icons.Rounded.Code,
                                        contentDescription = null,
                                        tint = ObsidianPrimary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = "GitHub Repository",
                                        color = Color.White,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }
                    }
                }

                // Card 2: Open Source Licenses
                item {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = ObsidianSurface,
                        border = BorderStroke(1.dp, ObsidianOutline),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { licensesExpanded = !licensesExpanded }
                                    .padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        Icons.Rounded.Description,
                                        contentDescription = null,
                                        tint = ObsidianPrimary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Text(
                                        text = "Open Source Licenses (${licenses.size})",
                                        color = ObsidianOnSurface,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                Icon(
                                    imageVector = if (licensesExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                    contentDescription = if (licensesExpanded) "Collapse" else "Expand",
                                    tint = ObsidianOnSurfaceVariant
                                )
                            }

                            AnimatedVisibility(visible = licensesExpanded) {
                                Column(
                                    modifier = Modifier.padding(top = 12.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    licenses.forEach { item ->
                                        Surface(
                                            onClick = { uriHandler.openUri(item.url) },
                                            shape = RoundedCornerShape(12.dp),
                                            color = ObsidianSurfaceVariant,
                                            border = BorderStroke(1.dp, ObsidianOutline),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.SpaceBetween
                                            ) {
                                                Text(
                                                    text = item.name,
                                                    color = ObsidianOnSurface,
                                                    fontSize = 13.sp,
                                                    fontWeight = FontWeight.Medium,
                                                    modifier = Modifier.weight(1f)
                                                )
                                                Spacer(modifier = Modifier.width(8.dp))
                                                Surface(
                                                    shape = RoundedCornerShape(50),
                                                    color = ObsidianPrimaryContainer,
                                                    border = BorderStroke(1.dp, ObsidianPrimary.copy(alpha = 0.6f))
                                                ) {
                                                    Text(
                                                        text = item.license,
                                                        color = ObsidianPrimary,
                                                        fontSize = 10.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Card 3: Copyright & Attributions
                item {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = ObsidianSurface,
                        border = BorderStroke(1.dp, ObsidianOutline),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    Icons.Rounded.VerifiedUser,
                                    contentDescription = null,
                                    tint = ObsidianPrimary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "Copyright & Attributions",
                                    color = ObsidianOnSurface,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                            }

                            Text(
                                text = "© 2026 Manu Jayaraj. All rights reserved.",
                                color = ObsidianOnSurface,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "• Material Icons — Apache License 2.0",
                                color = ObsidianOnSurfaceVariant,
                                fontSize = 12.sp
                            )
                            Text(
                                text = "• FFmpeg — ffmpeg.org (LGPL-2.1+)",
                                color = ObsidianPrimary,
                                fontSize = 12.sp,
                                modifier = Modifier.clickable { uriHandler.openUri("https://ffmpeg.org") }
                            )
                            Text(
                                text = "• Subtitle Providers — OpenSubtitles, SubDL",
                                color = ObsidianOnSurfaceVariant,
                                fontSize = 12.sp
                            )
                        }
                    }
                }
            }
        }
    }
}
