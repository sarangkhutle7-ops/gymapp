package com.gymapp

import android.app.Activity
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccessibilityNew
import androidx.compose.material.icons.filled.Assessment
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.gymapp.core.designsystem.ApexLoadingView
import com.gymapp.core.designsystem.ApexMuscleTheme
import com.gymapp.core.designsystem.ApexScreenBackdrop
import com.gymapp.core.designsystem.ApexTheme
import com.gymapp.core.designsystem.AppThemeMode
import com.gymapp.core.designsystem.rememberPressScale
import com.gymapp.data.GymRepository
import com.gymapp.feature.aicoach.AiCoachSheetContent
import com.gymapp.feature.auth.AuthScreen
import com.gymapp.feature.auth.AuthViewModel
import com.gymapp.feature.auth.OnboardingScreen
import com.gymapp.feature.home.HomeScreen
import com.gymapp.feature.home.HomeViewModel
import com.gymapp.feature.intelligence.MuscleIntelligenceScreen
import com.gymapp.feature.profile.ProfileScreen
import com.gymapp.feature.profile.ProfileViewModel
import com.gymapp.feature.progress.ProgressScreen
import com.gymapp.feature.splits.WorkoutHubScreen
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

enum class TopTab(val route: String, val label: String, val icon: ImageVector) {
    Home("home", "Home", Icons.Default.Home),
    Workout("workout", "Workout", Icons.Default.FitnessCenter),
    Body3D("body3d", "3D Body", Icons.Default.AccessibilityNew),
    Progress("progress", "Progress", Icons.Default.Assessment),
    Profile("profile", "Profile", Icons.Default.Person),
}

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    @Inject
    lateinit var repo: GymRepository

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val themeMode by repo.themeModeFlow.collectAsStateWithLifecycle(initialValue = AppThemeMode.DARK)
            val isDark = when (themeMode) {
                AppThemeMode.DARK -> true
                AppThemeMode.LIGHT -> false
                AppThemeMode.SYSTEM -> isSystemInDarkTheme()
            }
            val view = LocalView.current
            ApexMuscleTheme(darkTheme = isDark) {
                val bgColor = ApexTheme.colors.background
                if (!view.isInEditMode) {
                    SideEffect {
                        val window = (view.context as? Activity)?.window ?: return@SideEffect
                        window.decorView.setBackgroundColor(bgColor.toArgb())
                        val controller = WindowCompat.getInsetsController(window, view)
                        controller.isAppearanceLightStatusBars = !isDark
                        controller.isAppearanceLightNavigationBars = !isDark
                    }
                }
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = bgColor,
                    contentColor = ApexTheme.colors.textPrimary,
                ) {
                    ApexMuscleRootApp()
                }
            }
        }
    }
}

@Composable
fun ApexMuscleRootApp() {
    val authViewModel: AuthViewModel = hiltViewModel()
    val isLoggedIn by authViewModel.isLoggedIn.collectAsStateWithLifecycle()
    val cachedProfile by authViewModel.cachedProfile.collectAsStateWithLifecycle()
    var showOnboarding by remember { mutableStateOf(false) }

    AnimatedContent(
        targetState = isLoggedIn,
        transitionSpec = {
            fadeIn(tween(260)) togetherWith fadeOut(tween(200))
        },
        label = "rootAuthState",
    ) { logged ->
        when (logged) {
            null -> {
                ApexScreenBackdrop {
                    ApexLoadingView(message = "Preparing ApexMuscle...")
                }
            }
            false -> AuthScreen(viewModel = authViewModel)
            true -> {
                if (showOnboarding || (cachedProfile != null && !cachedProfile!!.onboardingCompleted)) {
                    OnboardingScreen(
                        viewModel = authViewModel,
                        onCompleted = { showOnboarding = false },
                    )
                } else {
                    MainTabShell(onOpenOnboarding = { showOnboarding = true })
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MainTabShell(onOpenOnboarding: () -> Unit) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = backStackEntry?.destination
    var showAiCoach by rememberSaveable { mutableStateOf(false) }
    val c = ApexTheme.colors
    val fabInteraction = remember { MutableInteractionSource() }
    val fabScale = rememberPressScale(fabInteraction)

    val navigateTab: (TopTab) -> Unit = { tab ->
        navController.navigate(tab.route) {
            popUpTo(TopTab.Home.route) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    ApexScreenBackdrop {
        Scaffold(
            containerColor = Color.Transparent,
            contentColor = c.textPrimary,
            floatingActionButton = {
                FloatingActionButton(
                    onClick = { showAiCoach = true },
                    interactionSource = fabInteraction,
                    containerColor = c.aiPurple,
                    contentColor = Color.White,
                    shape = RoundedCornerShape(16.dp),
                    elevation = FloatingActionButtonDefaults.elevation(defaultElevation = 6.dp),
                    modifier = Modifier.scale(fabScale),
                ) {
                    Icon(Icons.Default.AutoAwesome, contentDescription = "Open AI Coach")
                }
            },
            bottomBar = {
                Surface(
                    color = c.surface,
                    contentColor = c.textPrimary,
                    tonalElevation = 0.dp,
                ) {
                    Column {
                        HorizontalDivider(color = c.borderSubtle, thickness = 1.dp)
                        NavigationBar(
                            containerColor = c.surface,
                            contentColor = c.textPrimary,
                            tonalElevation = 0.dp,
                        ) {
                            TopTab.entries.forEach { tab ->
                                val selected = currentDestination?.hierarchy?.any { it.route == tab.route } == true
                                val iconScale by animateFloatAsState(
                                    targetValue = if (selected) 1.12f else 1.0f,
                                    animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                                    label = "navIconScale",
                                )
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = { navigateTab(tab) },
                                    icon = {
                                        Icon(
                                            tab.icon,
                                            contentDescription = tab.label,
                                            modifier = Modifier.scale(iconScale),
                                        )
                                    },
                                    label = {
                                        Text(
                                            tab.label,
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                            maxLines = 1,
                                            softWrap = false,
                                        )
                                    },
                                    colors = NavigationBarItemDefaults.colors(
                                        selectedIconColor = c.aiPurple,
                                        selectedTextColor = c.aiPurple,
                                        indicatorColor = c.aiPurpleBg,
                                        unselectedIconColor = c.textSecondary,
                                        unselectedTextColor = c.textSecondary,
                                    ),
                                )
                            }
                        }
                    }
                }
            },
        ) { padding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
            ) {
                NavHost(
                    navController = navController,
                    startDestination = TopTab.Home.route,
                    enterTransition = { fadeIn(tween(200)) },
                    exitTransition = { fadeOut(tween(150)) },
                ) {
                    composable(TopTab.Home.route) {
                        val vm: HomeViewModel = hiltViewModel()
                        HomeScreen(
                            viewModel = vm,
                            onOpenOnboarding = onOpenOnboarding,
                            onNavigateWorkout = { navigateTab(TopTab.Workout) },
                            onNavigateBody3D = { navigateTab(TopTab.Body3D) },
                            onNavigateProfile = { navigateTab(TopTab.Profile) },
                            onOpenAiCoach = { showAiCoach = true },
                        )
                    }
                    composable(TopTab.Workout.route) {
                        WorkoutHubScreen()
                    }
                    composable(TopTab.Body3D.route) {
                        MuscleIntelligenceScreen()
                    }
                    composable(TopTab.Progress.route) {
                        ProgressScreen(onOpenAiCoach = { showAiCoach = true })
                    }
                    composable(TopTab.Profile.route) {
                        val vm: ProfileViewModel = hiltViewModel()
                        ProfileScreen(
                            viewModel = vm,
                            onEditOnboarding = onOpenOnboarding,
                        )
                    }
                }
            }
        }
    }

    if (showAiCoach) {
        androidx.compose.material3.ModalBottomSheet(
            onDismissRequest = { showAiCoach = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = c.surface,
            contentColor = c.textPrimary,
            shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
            dragHandle = {
                Surface(
                    modifier = Modifier.padding(vertical = 10.dp),
                    shape = RoundedCornerShape(999.dp),
                    color = c.borderSubtle,
                    border = BorderStroke(0.dp, Color.Transparent),
                ) {
                    Box(modifier = Modifier.padding(horizontal = 20.dp, vertical = 2.dp))
                }
            },
        ) {
            AiCoachSheetContent(onClose = { showAiCoach = false })
        }
    }
}
