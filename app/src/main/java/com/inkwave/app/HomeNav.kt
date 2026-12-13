package com.inkwave.app

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.ShortNavigationBar
import androidx.compose.material3.ShortNavigationBarItem
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

/** The five places of the home bar. */
enum class HomeTab { HOME, DOCS, TOOLS, SETTINGS }

/**
 * The bottom bar of the home screen, built from the official Material 3 Expressive
 * ShortNavigationBar: Home, Documents, a highlighted Scan button in the middle, Tools and Settings.
 * Only Home and Tools stay on this screen; Documents and Settings open their own screens,
 * so no destination appears twice and back always returns here.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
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
    val scanLabel = tr("Scan", "Скан")
    ShortNavigationBar(modifier = modifier.fillMaxWidth(), containerColor = c.surface2, contentColor = c.text) {
        NavItem(IconKind.HOME, tr("Home", "Главная"), selected == HomeTab.HOME, onHome)
        NavItem(IconKind.LIBRARY, tr("Documents", "Документы"), false, onDocs)
        ShortNavigationBarItem(
            selected = false,
            onClick = onScan,
            icon = {
                Box(
                    Modifier.size(width = 56.dp, height = 36.dp).clip(RoundedCornerShape(18.dp)).background(c.primary),
                    contentAlignment = Alignment.Center
                ) { InkIcon(IconKind.SCAN, c.onPrimary, Modifier.size(26.dp)) }
            },
            label = { InkText(scanLabel, size = 12, weight = FontWeight.Bold, color = LocalContentColor.current, maxLines = 1) }
        )
        NavItem(IconKind.SLIDERS, tr("Tools", "Инструменты"), selected == HomeTab.TOOLS, onTools)
        NavItem(IconKind.GEAR, tr("Settings", "Настройки"), false, onSettings)
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun NavItem(icon: IconKind, label: String, isSelected: Boolean, onClick: () -> Unit) {
    ShortNavigationBarItem(
        selected = isSelected,
        onClick = onClick,
        icon = { InkIcon(icon, LocalContentColor.current, Modifier.size(24.dp)) },
        label = { InkText(label, size = 12, weight = if (isSelected) FontWeight.Bold else FontWeight.Medium, color = LocalContentColor.current, maxLines = 1) }
    )
}
