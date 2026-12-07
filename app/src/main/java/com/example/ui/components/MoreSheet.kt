package com.example.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.ui.theme.Sizes
import com.example.ui.theme.Space

/**
 * The fifth destination. Holds the three pages that are not daily-use plus the
 * four settings that used to sit as icon buttons in the top bar. One place for
 * "the rest of the app", instead of a drawer that mixed pages and no settings.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MoreSheet(
    sheetState: SheetState,
    isArabic: Boolean,
    isDarkTheme: Boolean,
    currentTab: AppTab,
    onDismiss: () -> Unit,
    onTabSelected: (AppTab) -> Unit,
    onToggleLanguage: () -> Unit,
    onToggleTheme: () -> Unit,
    onAccountClick: () -> Unit,
    onSyncClick: () -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = Space.screen)
                .padding(bottom = Space.xxl)
        ) {
            Text(
                text = if (isArabic) "المزيد" else "More",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(Space.md))

            listOf(AppTab.GOALS, AppTab.SURVEYS, AppTab.FILES).forEach { tab ->
                SheetRow(
                    icon = tab.unselectedIcon,
                    title = tab.title(isArabic),
                    selected = currentTab == tab,
                    tag = "drawer_" + tab.tag,
                    onClick = { onTabSelected(tab) }
                )
            }

            Spacer(modifier = Modifier.height(Space.lg))
            SectionHeader(title = if (isArabic) "الإعدادات" else "Settings")
            Spacer(modifier = Modifier.height(Space.xs))

            SheetRow(
                icon = Icons.Default.Translate,
                title = if (isArabic) "اللغة: العربية" else "Language: English",
                trailingText = if (isArabic) "EN" else "عربي",
                tag = "toggle_language_btn",
                onClick = onToggleLanguage
            )
            SheetRow(
                icon = if (isDarkTheme) Icons.Default.LightMode else Icons.Default.DarkMode,
                title = if (isArabic) "المظهر" else "Theme",
                trailingText = if (isDarkTheme) {
                    if (isArabic) "داكن" else "Dark"
                } else {
                    if (isArabic) "فاتح" else "Light"
                },
                tag = "toggle_theme_btn",
                onClick = onToggleTheme
            )
            SheetRow(
                icon = Icons.Default.Sync,
                title = if (isArabic) "المزامنة" else "Sync",
                tag = "sync_btn",
                onClick = onSyncClick
            )
            SheetRow(
                icon = Icons.Default.AccountCircle,
                title = if (isArabic) "الحساب" else "Account",
                tag = "account_btn",
                onClick = onAccountClick
            )
        }
    }
}

@Composable
private fun SheetRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    tag: String,
    onClick: () -> Unit,
    selected: Boolean = false,
    trailingText: String? = null
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp)
            .testTag(tag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Space.md)
    ) {
        IconMedallion(
            icon = icon,
            size = 38,
            containerColor = if (selected) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.surfaceVariant
            },
            contentColor = if (selected) {
                MaterialTheme.colorScheme.onPrimary
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            }
        )
        Text(
            text = title,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f)
        )
        if (trailingText != null) {
            Text(
                text = trailingText,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Icon(
            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(Sizes.iconSmall)
        )
    }
}
