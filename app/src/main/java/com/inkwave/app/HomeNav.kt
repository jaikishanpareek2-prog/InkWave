package com.inkwave.app

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.size
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.foundation.layout.RowScope
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

/** The five places of the home bar. */
enum class HomeTab { HOME, DOCS, TOOLS, SETTINGS }

/**
 * The bottom bar of the home screen, built from the official Material 3 Expressive
 * NavigationBar: Home, Documents, a highlighted Scan button in the middle, Tools and Settings.
 * Only Home and Tools stay on this screen; Documents and Settings open their own screens,
 * so no destination appears twice and back always returns here.
 */
@Composable
fun InkBottomBar(
    selected: HomeTab,
    onHome: () -> Unit,
    onDocs: () -> Unit,
    onScan: () -> Unit,
    onTools: () -> Unit,
    onSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    val c = Ink.colors
    NavigationBar(modifier = modifier.fillMaxWidth(), containerColor = c.surface2, contentColor = c.text) {
        BarItem(IconKind.HOME, tr("Home", "Главная"), selected == HomeTab.HOME, onHome)
        BarItem(IconKind.LIBRARY, tr("Documents", "Документы"), false, onDocs)
        NavigationBarItem(
            selected = false,
            onClick = onScan,
            icon = {
                Box(
                    Modifier.size(width = 56.dp, height = 32.dp).clip(RoundedCornerShape(18.dp)).background(c.primary),
                    contentAlignment = Alignment.Center
                ) { InkIcon(IconKind.SCAN, c.onPrimary, Modifier.size(26.dp)) }
            },
            label = { InkText(tr("Scan", "Скан"), size = 12, weight = FontWeight.Bold, color = c.text, maxLines = 1) }
        )
        BarItem(IconKind.SLIDERS, tr("Tools", "Инструменты"), selected == HomeTab.TOOLS, onTools)
        BarItem(IconKind.GEAR, tr("Settings", "Настройки"), false, onSettings)
    }
}

@Composable
private fun RowScope.BarItem(icon: IconKind, label: String, isSelected: Boolean, onClick: () -> Unit) {
    val c = Ink.colors
    NavigationBarItem(
        selected = isSelected,
        onClick = onClick,
        icon = { InkIcon(icon, if (isSelected) c.onPrimaryContainer else c.subtle, Modifier.size(24.dp)) },
        label = { InkText(label, size = 12, weight = if (isSelected) FontWeight.Bold else FontWeight.Medium, color = if (isSelected) c.text else c.subtle, maxLines = 1) },
        colors = NavigationBarItemDefaults.colors(indicatorColor = c.secondaryContainer)
    )
}
