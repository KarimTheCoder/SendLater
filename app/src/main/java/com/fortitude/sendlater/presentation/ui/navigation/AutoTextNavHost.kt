package com.fortitude.sendlater.presentation.ui.navigation

import android.net.Uri
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
import com.fortitude.sendlater.domain.gateway.OnboardingStore
import com.fortitude.sendlater.presentation.ui.calendar.ComposePrefill
import com.fortitude.sendlater.presentation.ui.compose.ComposeScreen
import com.fortitude.sendlater.presentation.ui.detail.DetailScreen
import com.fortitude.sendlater.presentation.ui.groups.GroupDetailScreen
import com.fortitude.sendlater.presentation.ui.home.HomeScreen
import com.fortitude.sendlater.presentation.ui.home.HomeTab
import com.fortitude.sendlater.presentation.ui.onboarding.OnboardingScreen
import com.fortitude.sendlater.presentation.ui.recipients.RecipientSelectionCodec
import com.fortitude.sendlater.presentation.ui.recipients.RecipientSelectionMode
import com.fortitude.sendlater.presentation.ui.recipients.SelectRecipientsScreen
import com.fortitude.sendlater.presentation.ui.settings.SettingsScreen
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

sealed interface LaunchDestination {
    data class Detail(val messageId: Long) : LaunchDestination
    data object CalendarTab : LaunchDestination
    data class Prefill(val prefill: ComposePrefill) : LaunchDestination
}

object Routes {
    const val ONBOARDING = "onboarding"
    const val HOME = "home?tab={tab}"
    const val SELECT_RECIPIENTS = "select_recipients?mode={mode}"
    const val COMPOSE =
        "compose?messageId={messageId}&duplicate={duplicate}&fromPicker={fromPicker}&eventKey={eventKey}&recipientAddress={recipientAddress}&recipientName={recipientName}&dateIso={dateIso}&occasion={occasion}&personName={personName}&relationship={relationship}"
    const val DETAIL = "detail/{messageId}"
    const val GROUP_DETAIL = "groups/{groupId}"
    const val SETTINGS = "settings"
    const val RESULT_RECIPIENT_SELECTION = "recipient_selection_result"

    fun home(tab: HomeTab = HomeTab.SCHEDULED): String = "home?tab=${tab.name}"
    fun selectRecipientsCreate(): String = "select_recipients?mode=${RecipientSelectionMode.CREATE.name}"
    fun selectRecipientsEdit(): String = "select_recipients?mode=${RecipientSelectionMode.EDIT.name}"
    fun composeNew(): String = "compose?messageId=-1&duplicate=false&fromPicker=false"
    fun composeFromPicker(): String = "compose?messageId=-1&duplicate=false&fromPicker=true"
    fun composeEdit(id: Long): String = "compose?messageId=$id&duplicate=false&fromPicker=false"
    fun composeDuplicate(id: Long): String = "compose?messageId=$id&duplicate=true&fromPicker=false"
    fun composeFromEvent(prefill: ComposePrefill): String = buildString {
        append("compose?messageId=-1&duplicate=false&fromPicker=false")
        append("&eventKey=").append(encode(prefill.eventKey))
        append("&recipientAddress=").append(encode(prefill.recipientAddress.orEmpty()))
        append("&recipientName=").append(encode(prefill.recipientName.orEmpty()))
        append("&dateIso=").append(encode(prefill.dateIso))
        append("&occasion=").append(encode(prefill.occasion.name))
        append("&personName=").append(encode(prefill.personName))
        append("&relationship=").append(encode(prefill.relationship?.name.orEmpty()))
    }

    fun detail(id: Long): String = "detail/$id"
    fun groupDetail(groupId: Long): String = "groups/$groupId"

    private fun encode(value: String): String = Uri.encode(value)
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
                Routes.home()
            } else {
                Routes.ONBOARDING
            }
        }
    }
}

@Composable
fun AutoTextNavHost(
    launchDestination: LaunchDestination? = null,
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
    val initialRoute = remember(resolvedStart) {
        when (launchDestination) {
            is LaunchDestination.Detail -> Routes.detail(launchDestination.messageId)
            LaunchDestination.CalendarTab, is LaunchDestination.Prefill -> Routes.home(HomeTab.CALENDAR)
            null -> resolvedStart
        }
    }
    var initialHandled by remember { mutableStateOf(false) }

    LaunchedEffect(launchDestination) {
        val dest = launchDestination ?: return@LaunchedEffect
        val firstRun = !initialHandled
        initialHandled = true
        when (dest) {
            is LaunchDestination.Prefill -> navController.navigate(Routes.composeFromEvent(dest.prefill))
            LaunchDestination.CalendarTab -> if (!firstRun) {
                navController.navigate(Routes.home(HomeTab.CALENDAR)) { launchSingleTop = true }
            }
            is LaunchDestination.Detail -> if (!firstRun) {
                navController.navigate(Routes.detail(dest.messageId)) { launchSingleTop = true }
            }
        }
    }

    NavHost(
        navController = navController,
        startDestination = initialRoute,
    ) {
        composable(Routes.ONBOARDING) {
            OnboardingScreen(
                onFinished = {
                    if (!navController.popBackStack(Routes.HOME, inclusive = false)) {
                        navController.navigate(Routes.home()) {
                            popUpTo(Routes.ONBOARDING) { inclusive = true }
                        }
                    }
                },
            )
        }

        composable(
            route = Routes.HOME,
            arguments = listOf(
                navArgument("tab") {
                    type = NavType.StringType
                    defaultValue = HomeTab.SCHEDULED.name
                },
            ),
        ) { backStackEntry ->
            val tabName = backStackEntry.arguments?.getString("tab").orEmpty()
            val initialTab = runCatching { HomeTab.valueOf(tabName) }.getOrDefault(HomeTab.SCHEDULED)
            HomeScreen(
                initialTab = initialTab,
                onNewMessage = { navController.navigate(Routes.selectRecipientsCreate()) },
                onMessageClick = { id -> navController.navigate(Routes.detail(id)) },
                onSettingsClick = { navController.navigate(Routes.SETTINGS) },
                onFixSetupClick = { navController.navigate(Routes.ONBOARDING) },
                onOpenComposePrefill = { prefill -> navController.navigate(Routes.composeFromEvent(prefill)) },
                onOpenComposeFromSelection = { navController.navigate(Routes.composeFromPicker()) },
                onGroupClick = { groupId -> navController.navigate(Routes.groupDetail(groupId)) },
            )
        }

        composable(
            route = Routes.SELECT_RECIPIENTS,
            arguments = listOf(
                navArgument("mode") {
                    type = NavType.StringType
                    defaultValue = RecipientSelectionMode.CREATE.name
                },
            ),
        ) {
            SelectRecipientsScreen(
                onBack = { navController.popBackStack() },
                onProceedToCompose = { navController.navigate(Routes.composeFromPicker()) },
                onConfirmEdit = { selection ->
                    navController.previousBackStackEntry
                        ?.savedStateHandle
                        ?.set(Routes.RESULT_RECIPIENT_SELECTION, RecipientSelectionCodec.encode(selection))
                    navController.popBackStack()
                },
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
                navArgument("fromPicker") {
                    type = NavType.BoolType
                    defaultValue = false
                },
                navArgument("eventKey") {
                    type = NavType.StringType
                    defaultValue = ""
                },
                navArgument("recipientAddress") {
                    type = NavType.StringType
                    defaultValue = ""
                },
                navArgument("recipientName") {
                    type = NavType.StringType
                    defaultValue = ""
                },
                navArgument("dateIso") {
                    type = NavType.StringType
                    defaultValue = ""
                },
                navArgument("occasion") {
                    type = NavType.StringType
                    defaultValue = ""
                },
                navArgument("personName") {
                    type = NavType.StringType
                    defaultValue = ""
                },
                navArgument("relationship") {
                    type = NavType.StringType
                    defaultValue = ""
                },
            ),
        ) { backStackEntry ->
            val fromPicker = backStackEntry.arguments?.getBoolean("fromPicker") ?: false
            val selectionResultJson by backStackEntry.savedStateHandle
                .getStateFlow<String?>(Routes.RESULT_RECIPIENT_SELECTION, null)
                .collectAsStateWithLifecycle()
            val incomingSelection = remember(selectionResultJson) {
                selectionResultJson?.let(RecipientSelectionCodec::decode)
            }
            ComposeScreen(
                onBack = { navController.popBackStack() },
                onSaved = {
                    if (fromPicker) {
                        if (!navController.popBackStack(Routes.HOME, inclusive = false)) {
                            navController.popBackStack()
                        }
                    } else {
                        navController.popBackStack()
                    }
                },
                onEditRecipients = { navController.navigate(Routes.selectRecipientsEdit()) },
                incomingSelection = incomingSelection,
                onConsumeIncomingSelection = {
                    backStackEntry.savedStateHandle.remove<String>(Routes.RESULT_RECIPIENT_SELECTION)
                },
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
                        navController.navigate(Routes.home()) {
                            popUpTo(0) { inclusive = true }
                        }
                    }
                },
                onEdit = { id -> navController.navigate(Routes.composeEdit(id)) },
                onDuplicate = { id -> navController.navigate(Routes.composeDuplicate(id)) },
            )
        }

        composable(
            route = Routes.GROUP_DETAIL,
            arguments = listOf(
                navArgument("groupId") { type = NavType.LongType },
            ),
        ) {
            GroupDetailScreen(onBack = { navController.popBackStack() })
        }

        composable(Routes.SETTINGS) {
            SettingsScreen(onBack = { navController.popBackStack() })
        }
    }
}
