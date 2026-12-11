package com.alphacorp.instaloader.ui.navigation

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import android.widget.Toast
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.alphacorp.instaloader.R
import com.alphacorp.instaloader.data.local.WatchlistStore
import com.alphacorp.instaloader.data.local.OperationLogStore
import com.alphacorp.instaloader.data.repository.DownloadRepository
import com.alphacorp.instaloader.data.repository.SessionRepository
import com.alphacorp.instaloader.domain.usecase.ParseInstagramInputUseCase
import com.alphacorp.instaloader.ui.activity.ActivityScreen
import com.alphacorp.instaloader.ui.archive.WatchlistScreen
import com.alphacorp.instaloader.ui.home.HomeScreen
import com.alphacorp.instaloader.ui.home.HomeViewModel
import com.alphacorp.instaloader.ui.login.LoginScreen
import com.alphacorp.instaloader.ui.login.LoginViewModel
import com.alphacorp.instaloader.ui.settings.SettingsScreen
import com.alphacorp.instaloader.ui.settings.SettingsViewModel
import com.alphacorp.instaloader.service.StoryScanScheduler

object Routes {
    const val HOME = "home"
    const val SETTINGS = "settings"
    const val LOGIN = "login"
    const val WATCHLIST = "watchlist"
    const val ACTIVITY = "activity"
}

@Composable
fun AppNavHost(
    downloadRepository: DownloadRepository,
    sessionRepository: SessionRepository,
    watchlistStore: WatchlistStore,
    parseInput: ParseInstagramInputUseCase,
    onStartDownload: (String) -> Unit,
    onCancelDownload: () -> Unit,
) {
    val navController = rememberNavController()
    val context = LocalContext.current
    NavHost(navController = navController, startDestination = Routes.HOME) {
        composable(Routes.HOME) {
            val viewModel: HomeViewModel = viewModel(
                factory = HomeViewModel.Factory(downloadRepository, parseInput, onStartDownload, onCancelDownload),
            )
            HomeScreen(
                viewModel = viewModel,
                onOpenSettings = { navController.navigate(Routes.SETTINGS) },
                onOpenLogin = { navController.navigate(Routes.LOGIN) },
                onOpenWatchlist = { navController.navigate(Routes.WATCHLIST) },
                onOpenActivity = { navController.navigate(Routes.ACTIVITY) },
                onScanStories = {
                    val enabledCount = watchlistStore.getAll().count { it.enabled }
                    if (enabledCount == 0) {
                        OperationLogStore.record(
                            context,
                            context.getString(R.string.activity_story_scan),
                            context.getString(R.string.activity_skipped),
                            context.getString(R.string.activity_no_enabled_accounts),
                        )
                        Toast.makeText(context, context.getString(R.string.activity_no_enabled_accounts), Toast.LENGTH_LONG).show()
                    } else {
                        StoryScanScheduler.runNow(context)
                        OperationLogStore.record(
                            context,
                            context.getString(R.string.activity_story_scan),
                            context.getString(R.string.activity_queued),
                            context.getString(R.string.activity_accounts_count, enabledCount),
                        )
                        Toast.makeText(context, context.getString(R.string.story_scan_queued), Toast.LENGTH_SHORT).show()
                    }
                },
            )
        }
        composable(Routes.SETTINGS) {
            val viewModel: SettingsViewModel = viewModel(factory = SettingsViewModel.Factory(downloadRepository))
            SettingsScreen(viewModel = viewModel, onBack = { navController.popBackStack() })
        }
        composable(Routes.WATCHLIST) {
            WatchlistScreen(
                store = watchlistStore,
                sessionRepository = sessionRepository,
                downloadRepository = downloadRepository,
                onBack = { navController.popBackStack() },
            )
        }
        composable(Routes.LOGIN) {
            val viewModel: LoginViewModel = viewModel(factory = LoginViewModel.Factory(sessionRepository, downloadRepository))
            LoginScreen(viewModel = viewModel, onBack = { navController.popBackStack() })
        }
        composable(Routes.ACTIVITY) {
            ActivityScreen(onBack = { navController.popBackStack() })
        }
    }
}
