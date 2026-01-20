package com.image2pdf.app.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext

// Light color scheme
private val LightColorScheme = lightColorScheme(
    primary = Color(0xFF2563EB),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFDBE9FF),
    onPrimaryContainer = Color(0xFF001946),
    secondary = Color(0xFF10B981),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFD1FAE5),
    onSecondaryContainer = Color(0xFF002114),
    tertiary = Color(0xFF6366F1),
    onTertiary = Color.White,
    error = Color(0xFFEF4444),
    onError = Color.White,
    background = Color(0xFFF8FAFC),
    onBackground = Color(0xFF0F172A),
    surface = Color.White,
    onSurface = Color(0xFF1E293B),
    surfaceVariant = Color(0xFFF1F5F9),
    onSurfaceVariant = Color(0xFF64748B),
    outline = Color(0xFFCBD5E1)
)

// Dark color scheme - Matches reference app design
private val DarkColorScheme = darkColorScheme(
    primary = Color(0xFF6C63FF),           // Purple primary (FAB, buttons)
    onPrimary = Color.White,
    primaryContainer = Color(0xFF5A52CC),   // Darker purple for pressed states
    onPrimaryContainer = Color.White,
    secondary = Color(0xFF4ECDC4),          // Teal accent (success states)
    onSecondary = Color.Black,
    secondaryContainer = Color(0xFF3BA99C),
    onSecondaryContainer = Color.White,
    tertiary = Color(0xFF818CF8),           // Light purple
    onTertiary = Color.White,
    error = Color(0xFFFF6B6B),              // Coral red for alerts
    onError = Color.White,
    background = Color(0xFF1A1B2E),         // Dark navy background
    onBackground = Color(0xFFF1F5F9),
    surface = Color(0xFF252640),            // Card/surface color
    onSurface = Color(0xFFFFFFFF),          // White text
    surfaceVariant = Color(0xFF2D2E45),     // Slightly lighter surface
    onSurfaceVariant = Color(0xFF9E9EA7),   // Gray secondary text
    outline = Color(0xFF3A3B55)             // Border color
)

@Composable
fun PixScanTheme(
    darkTheme: Boolean = true, // Always use dark theme
    dynamicColor: Boolean = false, // Disabled for brand consistency
    content: @Composable () -> Unit
) {
    // Always use dark color scheme for this app
    val colorScheme = DarkColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        content = content
    )
}
