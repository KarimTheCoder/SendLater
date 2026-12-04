package com.envobyte.autotext.presentation.ui.navigation

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.envobyte.autotext.domain.gateway.OnboardingStore
import com.envobyte.autotext.presentation.ui.compose.ComposeScreen
import com.envobyte.autotext.presentation.ui.detail.DetailScreen
import com.envobyte.autotext.presentation.ui.home.HomeScreen
import com.envobyte.autotext.presentation.ui.onboarding.OnboardingScreen
import com.envobyte.autotext.presentation.ui.settings.SettingsScreen
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

object Routes {
    const val ONBOARDING = "onboarding"
    const val HOME = "home"
    const val COMPOSE = "compose?messageId={messageId}&duplicate={duplicate}"
    const val DETAIL = "detail/{messageId}"
    const val SETTINGS = "settings"

    fun composeNew(): String = "compose?messageId=-1&duplicate=false"
    fun composeEdit(id: Long): String = "compose?messageId=$id&duplicate=false"
    fun composeDuplicate(id: Long): String = "compose?messageId=$id&duplicate=true"
    fun detail(id: Long): String = "detail/$id"
}

@HiltViewModel
class MainViewModel @Inject constructor(
    private val onboardingStore: OnboardingStore,
) : ViewModel() {

    private val _startRoute = MutableStateFlow<String?>(null)
    val startRoute: StateFlow<String?> = _startRoute.asStateFlow()

    init {
        viewModelScope.launch {
            _startRoute.value = if (onboardingStore.isOnboardingCompleted()) {
                Routes.HOME
            } else {
                Routes.ONBOARDING
            }
        }
    }
}

@Composable
fun AutoTextNavHost(
    initialMessageId: Long? = null,
    mainViewModel: MainViewModel = hiltViewModel(),
) {
    val startRoute by mainViewModel.startRoute.collectAsStateWithLifecycle()
    val resolvedStart = startRoute
    if (resolvedStart == null) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
        return
    }

    val navController = rememberNavController()

    NavHost(
        navController = navController,
        startDestination = if (initialMessageId != null && initialMessageId > 0L) {
            Routes.detail(initialMessageId)
        } else {
            resolvedStart
        },
    ) {
        composable(Routes.ONBOARDING) {
            OnboardingScreen(
                onFinished = {
                    if (!navController.popBackStack(Routes.HOME, inclusive = false)) {
                        navController.navigate(Routes.HOME) {
                            popUpTo(Routes.ONBOARDING) { inclusive = true }
                        }
                    }
                },
            )
        }

        composable(Routes.HOME) {
            HomeScreen(
                onNewMessage = { navController.navigate(Routes.composeNew()) },
                onMessageClick = { id -> navController.navigate(Routes.detail(id)) },
                onSettingsClick = { navController.navigate(Routes.SETTINGS) },
                onFixSetupClick = { navController.navigate(Routes.ONBOARDING) },
            )
        }

        composable(
            route = Routes.COMPOSE,
            arguments = listOf(
                navArgument("messageId") {
                    type = NavType.LongType
                    defaultValue = -1L
                },
                navArgument("duplicate") {
                    type = NavType.BoolType
                    defaultValue = false
                },
            ),
        ) {
            ComposeScreen(
                onBack = { navController.popBackStack() },
                onSaved = { navController.popBackStack() },
            )
        }

        composable(
            route = Routes.DETAIL,
            arguments = listOf(
                navArgument("messageId") { type = NavType.LongType },
            ),
        ) {
            DetailScreen(
                onBack = {
                    if (!navController.popBackStack()) {
                        navController.navigate(Routes.HOME) {
                            popUpTo(0) { inclusive = true }
                        }
                    }
                },
                onEdit = { id -> navController.navigate(Routes.composeEdit(id)) },
                onDuplicate = { id -> navController.navigate(Routes.composeDuplicate(id)) },
            )
        }

        composable(Routes.SETTINGS) {
            SettingsScreen(onBack = { navController.popBackStack() })
        }
    }
}
