package com.inkwave.app

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.ShortNavigationBar
import androidx.compose.material3.ShortNavigationBarItem
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

/** The four places of the home bar. */
enum class HomeTab { HOME, DOCS, TOOLS, SETTINGS }

/**
 * The bottom bar of the home screen, built from the official Material 3 Expressive
 * ShortNavigationBar: Home, Documents, Tools and Settings. Scan is the extended button above it.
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
    Column(modifier.fillMaxWidth()) {
        Box(Modifier.fillMaxWidth().padding(end = 16.dp, bottom = 12.dp), contentAlignment = Alignment.CenterEnd) {
            ExtendedFloatingActionButton(
                text = { InkText(scanLabel, size = 16, weight = FontWeight.Bold, color = c.onPrimary, maxLines = 1) },
                icon = { InkIcon(IconKind.SCAN, c.onPrimary, Modifier.size(24.dp)) },
                onClick = onScan,
                containerColor = c.primary,
                contentColor = c.onPrimary
            )
        }
        ShortNavigationBar(containerColor = c.surface2, contentColor = c.text) {
            NavItem(IconKind.HOME, tr("Home", "Главная"), selected == HomeTab.HOME, onHome)
            NavItem(IconKind.LIBRARY, tr("Documents", "Документы"), false, onDocs)
            NavItem(IconKind.SLIDERS, tr("Tools", "Инструменты"), selected == HomeTab.TOOLS, onTools)
            NavItem(IconKind.GEAR, tr("Settings", "Настройки"), false, onSettings)
        }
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
