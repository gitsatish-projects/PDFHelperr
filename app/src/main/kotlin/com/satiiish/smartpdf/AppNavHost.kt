package com.satiiish.smartpdf

import android.net.Uri
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.satiiish.smartpdf.feature.compress.CompressPdfScreen
import com.satiiish.smartpdf.feature.editor.PdfEditorScreen
import com.satiiish.smartpdf.feature.history.HistoryScreen
import com.satiiish.smartpdf.feature.home.HomeScreen
import com.satiiish.smartpdf.feature.merge.MergePdfsScreen
import com.satiiish.smartpdf.feature.ocr.OcrScreen
import com.satiiish.smartpdf.feature.scanner.ScannerAndImageToPdfScreen
import com.satiiish.smartpdf.feature.security.PdfSecurityScreen
import com.satiiish.smartpdf.feature.settings.AboutSupportScreen
import com.satiiish.smartpdf.feature.settings.PrivacyInfoScreen
import com.satiiish.smartpdf.feature.settings.SettingsScreen
import com.satiiish.smartpdf.feature.split.SplitAndOrganizeScreen
import com.satiiish.smartpdf.feature.subscription.SubscriptionScreen
import com.satiiish.smartpdf.feature.viewer.PdfViewerScreen

object AppRoutes {
    const val HOME = "home"
    const val RECENTS = "recents"
    const val FAVORITES = "favorites"
    const val SETTINGS = "settings"
    const val VIEWER = "viewer?uri={uri}"
    const val MERGE = "merge"
    const val SPLIT = "split"
    const val COMPRESS = "compress"
    const val SCANNER = "scanner"
    const val OCR = "ocr"
    const val EDITOR = "editor"
    const val SECURITY = "security"
    const val SUBSCRIPTION = "subscription"
    const val PRIVACY = "privacy"
    const val ABOUT = "about"

    fun viewerRoute(uriString: String): String = "viewer?uri=${Uri.encode(uriString)}"
}

@Composable
fun PdfHelperrNavHost(initialExternalPdfUri: String?) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route

    val topLevelRoutes = setOf(AppRoutes.HOME, AppRoutes.RECENTS, AppRoutes.FAVORITES, AppRoutes.SETTINGS)
    val showBottomBar = currentRoute in topLevelRoutes

    val startDestination = if (!initialExternalPdfUri.isNullOrBlank()) {
        AppRoutes.viewerRoute(initialExternalPdfUri)
    } else {
        AppRoutes.HOME
    }

    Scaffold(
        bottomBar = {
            if (showBottomBar) {
                NavigationBar {
                    NavigationBarItem(
                        selected = currentRoute == AppRoutes.HOME,
                        onClick = {
                            navController.navigate(AppRoutes.HOME) {
                                popUpTo(AppRoutes.HOME) { inclusive = false }
                                launchSingleTop = true
                            }
                        },
                        icon = { Icon(Icons.Default.Home, contentDescription = "Home") },
                        label = { Text("Home") }
                    )
                    NavigationBarItem(
                        selected = currentRoute == AppRoutes.RECENTS,
                        onClick = {
                            navController.navigate(AppRoutes.RECENTS) {
                                popUpTo(AppRoutes.HOME) { inclusive = false }
                                launchSingleTop = true
                            }
                        },
                        icon = { Icon(Icons.Default.History, contentDescription = "Recent") },
                        label = { Text("Recent") }
                    )
                    NavigationBarItem(
                        selected = currentRoute == AppRoutes.FAVORITES,
                        onClick = {
                            navController.navigate(AppRoutes.FAVORITES) {
                                popUpTo(AppRoutes.HOME) { inclusive = false }
                                launchSingleTop = true
                            }
                        },
                        icon = { Icon(Icons.Default.Favorite, contentDescription = "Favorites") },
                        label = { Text("Favorites") }
                    )
                    NavigationBarItem(
                        selected = currentRoute == AppRoutes.SETTINGS,
                        onClick = {
                            navController.navigate(AppRoutes.SETTINGS) {
                                popUpTo(AppRoutes.HOME) { inclusive = false }
                                launchSingleTop = true
                            }
                        },
                        icon = { Icon(Icons.Default.Settings, contentDescription = "Settings") },
                        label = { Text("Settings") }
                    )
                }
            }
        }
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = startDestination,
            modifier = Modifier.padding(bottom = innerPadding.calculateBottomPadding())
        ) {
            composable(AppRoutes.HOME) {
                HomeScreen(
                    onOpenPdf = { uri -> navController.navigate(AppRoutes.viewerRoute(uri)) },
                    onNavigateTool = { toolId ->
                        when (toolId) {
                            "merge" -> navController.navigate(AppRoutes.MERGE)
                            "split" -> navController.navigate(AppRoutes.SPLIT)
                            "compress" -> navController.navigate(AppRoutes.COMPRESS)
                            "scanner" -> navController.navigate(AppRoutes.SCANNER)
                            "ocr" -> navController.navigate(AppRoutes.OCR)
                            "editor" -> navController.navigate(AppRoutes.EDITOR)
                            "security" -> navController.navigate(AppRoutes.SECURITY)
                            "history" -> navController.navigate(AppRoutes.RECENTS)
                        }
                    },
                    onOpenPremium = { navController.navigate(AppRoutes.SUBSCRIPTION) },
                    onOpenSettings = { navController.navigate(AppRoutes.SETTINGS) }
                )
            }

            composable(AppRoutes.RECENTS) {
                HistoryScreen(
                    initialTab = 0,
                    onOpenPdf = { uri -> navController.navigate(AppRoutes.viewerRoute(uri)) }
                )
            }

            composable(AppRoutes.FAVORITES) {
                HistoryScreen(
                    initialTab = 1,
                    onOpenPdf = { uri -> navController.navigate(AppRoutes.viewerRoute(uri)) }
                )
            }

            composable(AppRoutes.SETTINGS) {
                SettingsScreen(
                    onNavigateBack = { navController.navigate(AppRoutes.HOME) },
                    onOpenPrivacyInfo = { navController.navigate(AppRoutes.PRIVACY) },
                    onOpenAboutSupport = { navController.navigate(AppRoutes.ABOUT) },
                    onOpenSubscription = { navController.navigate(AppRoutes.SUBSCRIPTION) }
                )
            }

            composable(
                route = AppRoutes.VIEWER,
                arguments = listOf(navArgument("uri") { type = NavType.StringType; defaultValue = "" })
            ) { entry ->
                val uri = entry.arguments?.getString("uri").orEmpty()
                PdfViewerScreen(
                    uriString = uri,
                    onNavigateBack = {
                        if (!navController.popBackStack()) {
                            navController.navigate(AppRoutes.HOME)
                        }
                    }
                )
            }

            composable(AppRoutes.MERGE) {
                MergePdfsScreen(
                    onNavigateBack = { navController.popBackStack() },
                    onOpenPdf = { uri -> navController.navigate(AppRoutes.viewerRoute(uri)) }
                )
            }

            composable(AppRoutes.SPLIT) {
                SplitAndOrganizeScreen(
                    onNavigateBack = { navController.popBackStack() },
                    onOpenPdf = { uri -> navController.navigate(AppRoutes.viewerRoute(uri)) }
                )
            }

            composable(AppRoutes.COMPRESS) {
                CompressPdfScreen(
                    onNavigateBack = { navController.popBackStack() },
                    onOpenPdf = { uri -> navController.navigate(AppRoutes.viewerRoute(uri)) }
                )
            }

            composable(AppRoutes.SCANNER) {
                ScannerAndImageToPdfScreen(
                    onNavigateBack = { navController.popBackStack() },
                    onOpenPdf = { uri -> navController.navigate(AppRoutes.viewerRoute(uri)) }
                )
            }

            composable(AppRoutes.OCR) {
                OcrScreen(
                    onNavigateBack = { navController.popBackStack() }
                )
            }

            composable(AppRoutes.EDITOR) {
                PdfEditorScreen(
                    onNavigateBack = { navController.popBackStack() },
                    onOpenPdf = { uri -> navController.navigate(AppRoutes.viewerRoute(uri)) }
                )
            }

            composable(AppRoutes.SECURITY) {
                PdfSecurityScreen(
                    onNavigateBack = { navController.popBackStack() },
                    onOpenPdf = { uri -> navController.navigate(AppRoutes.viewerRoute(uri)) }
                )
            }

            composable(AppRoutes.SUBSCRIPTION) {
                SubscriptionScreen(onNavigateBack = { navController.popBackStack() })
            }

            composable(AppRoutes.PRIVACY) {
                PrivacyInfoScreen(onNavigateBack = { navController.popBackStack() })
            }

            composable(AppRoutes.ABOUT) {
                AboutSupportScreen(
                    appVersionName = BuildConfig.VERSION_NAME,
                    onNavigateBack = { navController.popBackStack() }
                )
            }
        }
    }
}
