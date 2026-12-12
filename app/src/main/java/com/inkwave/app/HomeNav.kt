package com.inkwave.app

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

/** The four places of the home bar. */
enum class HomeTab { HOME, DOCS, TOOLS, SETTINGS }

/**
 * The bottom bar of the home screen: Home, Documents, a centre Scan button, Tools and Settings.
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
    Column(
        modifier
            .fillMaxWidth()
            .background(c.surface2, RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp))
            .navigationBarsPadding()
    ) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 6.dp).padding(top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            BarItem(IconKind.HOME, tr("Home", "Главная"), selected == HomeTab.HOME, Modifier.weight(1f), onHome)
            BarItem(IconKind.LIBRARY, tr("Documents", "Документы"), false, Modifier.weight(1f), onDocs)
            ScanSlot(onScan)
            BarItem(IconKind.SLIDERS, tr("Tools", "Инструменты"), selected == HomeTab.TOOLS, Modifier.weight(1f), onTools)
            BarItem(IconKind.GEAR, tr("Settings", "Настройки"), false, Modifier.weight(1f), onSettings)
        }
    }
}

@Composable
private fun ScanSlot(onScan: () -> Unit) {
    val c = Ink.colors
    val label = tr("Scan", "Скан")
    Column(
        Modifier.width(76.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            Modifier
                .size(56.dp)
                .inkClick(hap = Hap.MEDIUM, onClick = onScan)
                .clip(RoundedCornerShape(20.dp))
                .background(c.primary)
                .semantics { contentDescription = label },
            contentAlignment = Alignment.Center
        ) {
            InkIcon(IconKind.SCAN, c.onPrimary, Modifier.size(28.dp))
        }
        Spacer(Modifier.height(2.dp))
        InkText(label, size = 11, weight = FontWeight.SemiBold, color = c.text, maxLines = 1, align = TextAlign.Center)
    }
}

@Composable
private fun BarItem(icon: IconKind, label: String, isSelected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val c = Ink.colors
    Column(
        modifier
            .defaultMinSize(minHeight = if (A11y.largeButtons) 64.dp else 56.dp)
            .inkClick(onClick = onClick)
            .semantics {
                role = Role.Tab
                selected = isSelected
                contentDescription = label
            },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            Modifier
                .width(56.dp)
                .height(30.dp)
                .clip(RoundedCornerShape(15.dp))
                .background(if (isSelected) c.secondaryContainer else androidx.compose.ui.graphics.Color.Transparent),
            contentAlignment = Alignment.Center
        ) {
            InkIcon(icon, if (isSelected) c.onPrimaryContainer else c.subtle, Modifier.size(22.dp))
        }
        Spacer(Modifier.height(2.dp))
        InkText(
            label,
            size = 11,
            weight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
            color = if (isSelected) c.text else c.subtle,
            maxLines = 1,
            align = TextAlign.Center
        )
    }
}
