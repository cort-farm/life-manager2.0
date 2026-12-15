package com.example.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Assignment
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.outlined.Assignment
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.LocalFireDepartment
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.ui.theme.Sizes

enum class AppTab(
    val titleAr: String,
    val titleEn: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val tag: String
) {
    HABITS("العادات", "Habits", Icons.Filled.LocalFireDepartment, Icons.Outlined.LocalFireDepartment, "tab_habits"),
    TASKS("المهام", "Tasks", Icons.Filled.CheckCircle, Icons.Outlined.CheckCircle, "tab_tasks"),
    CALENDAR("الجدول", "Schedule", Icons.Filled.CalendarMonth, Icons.Outlined.CalendarMonth, "tab_calendar"),
    DATA("البيانات", "Data", Icons.Filled.Folder, Icons.Outlined.Folder, "tab_data"),
    SURVEYS("الاستبيانات", "Surveys", Icons.Filled.Assignment, Icons.Outlined.Assignment, "tab_surveys"),
    TIMER("المؤقت", "Timer", Icons.Filled.Timer, Icons.Outlined.Timer, "tab_timer"),
    FILES("الملفات", "Files", Icons.Filled.FolderOpen, Icons.Outlined.FolderOpen, "tab_files");

    fun title(isArabic: Boolean) = if (isArabic) titleAr else titleEn
}

/**
 * Five destinations: the four places he actually lives in, plus "More" for
 * Data, Surveys, Files and settings. Nothing is hidden behind a hamburger any
 * more, and the bar never moves between screens.
 */
@Composable
fun BottomNavBar(
    currentTab: AppTab,
    onTabSelected: (AppTab) -> Unit,
    onMoreClick: () -> Unit,
    isArabic: Boolean,
    moreSelected: Boolean = false,
    modifier: Modifier = Modifier
) {
    // The calendar takes the third slot because planning the day is a daily act;
    // Data moved into More with the other reference screens.
    val primaryTabs = listOf(AppTab.HABITS, AppTab.TASKS, AppTab.CALENDAR, AppTab.TIMER)

    Surface(color = MaterialTheme.colorScheme.surface, modifier = modifier.fillMaxWidth()) {
        Column {
            HairLine()
            NavigationBar(
                windowInsets = WindowInsets.navigationBars,
                containerColor = MaterialTheme.colorScheme.surface,
                tonalElevation = 0.dp
            ) {
                primaryTabs.forEach { tab ->
                    NavItem(
                        selected = !moreSelected && currentTab == tab,
                        icon = if (!moreSelected && currentTab == tab) tab.selectedIcon else tab.unselectedIcon,
                        label = tab.title(isArabic),
                        tag = tab.tag,
                        onClick = { onTabSelected(tab) }
                    )
                }
                NavItem(
                    selected = moreSelected,
                    icon = if (moreSelected) Icons.Filled.GridView else Icons.Outlined.GridView,
                    label = if (isArabic) "المزيد" else "More",
                    tag = "tab_more",
                    onClick = onMoreClick
                )
            }
        }
    }
}

@Composable
private fun androidx.compose.foundation.layout.RowScope.NavItem(
    selected: Boolean,
    icon: ImageVector,
    label: String,
    tag: String,
    onClick: () -> Unit
) {
    NavigationBarItem(
        selected = selected,
        onClick = onClick,
        icon = {
            Icon(
                imageVector = icon,
                contentDescription = label,
                modifier = Modifier.size(Sizes.navIcon)
            )
        },
        label = {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                maxLines = 1
            )
        },
        colors = NavigationBarItemDefaults.colors(
            selectedIconColor = MaterialTheme.colorScheme.primary,
            selectedTextColor = MaterialTheme.colorScheme.primary,
            indicatorColor = MaterialTheme.colorScheme.primaryContainer,
            unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
            unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
        ),
        modifier = Modifier.testTag(tag)
    )
}
