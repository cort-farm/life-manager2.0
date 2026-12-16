package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Scaffold
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.settings.AppSettings
import com.example.ui.auth.LoginScreen
import com.example.ui.celebration.CelebrationHost
import com.example.ui.components.AppTab
import com.example.ui.components.BottomNavBar
import com.example.ui.components.MoreSheet
import com.example.ui.components.ScreenTopBar
import com.example.ui.data.PersonalDataScreen
import com.example.ui.data.PersonalDataViewModel
import com.example.ui.files.FilesScreen
import com.example.ui.habits.HabitReviewHost
import com.example.ui.habits.HabitsScreen
import com.example.ui.habits.HabitsViewModel
import com.example.ui.calendar.CalendarScreen
import com.example.ui.surveys.SurveysScreen
import com.example.ui.surveys.SurveysViewModel
import com.example.ui.tasks.TasksScreen
import com.example.ui.tasks.TasksViewModel
import com.example.ui.timer.TimerScreen
import com.example.util.DateTimeUtils
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen(
    isDarkTheme: Boolean,
    onToggleTheme: () -> Unit,
    /** The day a tap on the home-screen widget asked for, if any. */
    widgetDay: Long? = null,
    /** True on a fresh launch: the app opens on the calendar, on the month. */
    coldStart: Boolean = false,
    modifier: Modifier = Modifier
) {
    // The language choice is stored on the device, so it survives restarts.
    val context = LocalContext.current
    val settings = remember { AppSettings(context) }
    var isArabic by remember { mutableStateOf(settings.isArabic) }
    // The calendar is what he opens the app for, so a fresh launch lands there. The widget also
    // opens the calendar, on the day it is showing.
    var currentTab by remember { mutableStateOf(AppTab.CALENDAR) }
    var showLogin by remember { mutableStateOf(false) }
    var showMore by remember { mutableStateOf(false) }

    val tasksViewModel: TasksViewModel = viewModel()
    val habitsViewModel: HabitsViewModel = viewModel()
    val personalDataViewModel: PersonalDataViewModel = viewModel()
    val surveysViewModel: SurveysViewModel = viewModel()

    val layoutDirection = if (isArabic) LayoutDirection.Rtl else LayoutDirection.Ltr
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()

    CompositionLocalProvider(LocalLayoutDirection provides layoutDirection) {
        BackHandler(enabled = showMore) { showMore = false }
        BackHandler(enabled = showLogin) { showLogin = false }
        BackHandler(enabled = !showLogin && currentTab != AppTab.HABITS) { currentTab = AppTab.HABITS }

        if (showLogin) {
            LoginScreen(
                isArabic = isArabic,
                onNavigateBack = { showLogin = false }
            )
            return@CompositionLocalProvider
        }

        Scaffold(
            topBar = {
                ScreenTopBar(
                    title = currentTab.title(isArabic),
                    subtitle = if (currentTab == AppTab.HABITS || currentTab == AppTab.TASKS) {
                        DateTimeUtils.formatShortDate(System.currentTimeMillis(), isArabic)
                    } else {
                        null
                    }
                )
            },
            bottomBar = {
                BottomNavBar(
                    currentTab = currentTab,
                    onTabSelected = {
                        showMore = false
                        currentTab = it
                    },
                    onMoreClick = { showMore = true },
                    isArabic = isArabic,
                    moreSelected = showMore
                )
            },
            containerColor = androidx.compose.material3.MaterialTheme.colorScheme.background,
            modifier = modifier.fillMaxSize()
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                Crossfade(
                    targetState = currentTab,
                    animationSpec = tween(durationMillis = 180),
                    label = "tab_crossfade"
                ) { tab ->
                    when (tab) {
                        AppTab.TASKS -> TasksScreen(viewModel = tasksViewModel, isArabic = isArabic)
                        AppTab.HABITS -> HabitsScreen(viewModel = habitsViewModel, isArabic = isArabic)
                        AppTab.CALENDAR -> CalendarScreen(
                            viewModel = tasksViewModel,
                            isArabic = isArabic,
                            initialDay = widgetDay,
                            // A fresh launch opens on the month; the widget opens the day it
                            // is showing, which is the point of tapping it.
                            startOnMonth = coldStart && widgetDay == null
                        )
                        AppTab.DATA -> PersonalDataScreen(viewModel = personalDataViewModel, isArabic = isArabic)
                        AppTab.SURVEYS -> SurveysScreen(viewModel = surveysViewModel, isArabic = isArabic)
                        AppTab.TIMER -> TimerScreen(isArabic = isArabic)
                        AppTab.FILES -> FilesScreen(isArabic = isArabic)
                    }
                }

                // Joyful surprises overlay every tab when something is achieved.
                CelebrationHost(isArabic = isArabic)
                // Asks about the morning / evening habits once their window has ended.
                HabitReviewHost(isArabic = isArabic)
            }
        }

        if (showMore) {
            MoreSheet(
                sheetState = sheetState,
                isArabic = isArabic,
                isDarkTheme = isDarkTheme,
                currentTab = currentTab,
                onDismiss = { showMore = false },
                onTabSelected = { tab ->
                    scope.launch { sheetState.hide() }.invokeOnCompletion {
                        showMore = false
                        currentTab = tab
                    }
                },
                onToggleLanguage = {
                    val nextArabic = !isArabic
                    isArabic = nextArabic
                    settings.setArabic(nextArabic)
                },
                onToggleTheme = onToggleTheme,
                onAccountClick = {
                    showMore = false
                    showLogin = true
                },
                onSyncClick = {
                    showMore = false
                    showLogin = true
                }
            )
        }
    }
}
