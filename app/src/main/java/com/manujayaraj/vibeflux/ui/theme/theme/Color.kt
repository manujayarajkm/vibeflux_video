package com.manujayaraj.vibeflux.ui.theme

import androidx.compose.ui.graphics.Color

// VibeFlux Obsidian Palette
val ObsidianBackground = Color(0xFF040A0E)
val ObsidianRadialGlow = Color(0xFF0A1C22)
val ObsidianSurface = Color(0xFF0D1519)
val ObsidianSurfaceVariant = Color(0xFF151D22)
val ObsidianOutline = Color(0xFF1E2C33)
val ObsidianPrimary = Color(0xFF06B6D4)
val ObsidianPrimaryContainer = Color(0xFF0D323A)
val ObsidianOnSurface = Color(0xFFF1F5F9)
val ObsidianOnSurfaceVariant = Color(0xFF8598A4)

// AMOLED Black Overrides
val AmoledBackground = Color(0xFF000000)
val AmoledSurface = Color(0xFF080D10)

// Legacy / Shared Aliases mapped to Obsidian Palette
val BgCanvas = ObsidianBackground
val GlassCardBg = ObsidianSurface.copy(alpha = 0.88f)
val GlassCardHover = ObsidianSurfaceVariant
val GlassStroke = ObsidianOutline
val GlassSearchBg = ObsidianSurfaceVariant
val GlassSheetBg = ObsidianSurface

// Accents
val AccentCyan = ObsidianPrimary
val AccentCyanGlow = Color(0x5906B6D4)
val AccentCyanDim = ObsidianPrimaryContainer

val AccentPurple = Color(0xFFB388FF)
val AccentPurpleDim = Color(0x24B388FF)

val AccentRed = Color(0xFFFF5252)
val AccentRedDim = Color(0x29FF5252)

// Text
val TextPrimary = ObsidianOnSurface
val TextSecondary = ObsidianOnSurfaceVariant
val TextTertiary = Color(0xFF526370)
