package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import coil.ImageLoader
import coil.Coil
import coil.decode.VideoFrameDecoder
import com.example.ui.i18n.AppLanguage
import com.example.ui.i18n.EnglishStrings
import com.example.ui.i18n.HindiStrings
import com.example.ui.i18n.LocalAppStrings
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.EditorScreen
import com.example.ui.screens.ExportScreen
import com.example.ui.screens.SplashScreen
import com.example.ui.screens.ThumbnailCreatorScreen
import com.example.ui.theme.SkVideoEditorTheme
import com.example.ui.viewmodel.StudioViewModel

object StudioRoutes {
    const val SPLASH = "splash"
    const val DASHBOARD = "dashboard"
    const val EDITOR = "editor"
    const val EXPORT = "export"
    const val THUMBNAIL = "thumbnail"
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)

        // Register Coil VideoFrameDecoder globally so video clips render real video thumbnails
        val imageLoader = ImageLoader.Builder(applicationContext)
            .components {
                add(VideoFrameDecoder.Factory())
            }
            .crossfade(true)
            .build()
        Coil.setImageLoader(imageLoader)

        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )

        setContent {
            SkVideoEditorApp()
        }
    }
}

@Composable
fun SkVideoEditorApp(
    viewModel: StudioViewModel = viewModel()
) {
    val language by viewModel.language.collectAsStateWithLifecycle()
    val strings = if (language == AppLanguage.HINDI) HindiStrings else EnglishStrings
    val navController = rememberNavController()

    SkVideoEditorTheme {
        CompositionLocalProvider(LocalAppStrings provides strings) {
            NavHost(
                navController = navController,
                startDestination = StudioRoutes.SPLASH
            ) {
                composable(StudioRoutes.SPLASH) {
                    SplashScreen(
                        onFinished = {
                            navController.navigate(StudioRoutes.DASHBOARD) {
                                popUpTo(StudioRoutes.SPLASH) { inclusive = true }
                            }
                        }
                    )
                }

                composable(StudioRoutes.DASHBOARD) {
                    DashboardScreen(
                        viewModel = viewModel,
                        onOpenEditor = {
                            navController.navigate(StudioRoutes.EDITOR)
                        },
                        onOpenThumbnailCreator = {
                            navController.navigate(StudioRoutes.THUMBNAIL)
                        }
                    )
                }

                composable(StudioRoutes.EDITOR) {
                    EditorScreen(
                        viewModel = viewModel,
                        onBack = { navController.popBackStack() },
                        onOpenExport = { navController.navigate(StudioRoutes.EXPORT) }
                    )
                }

                composable(StudioRoutes.EXPORT) {
                    ExportScreen(
                        viewModel = viewModel,
                        onBack = { navController.popBackStack() }
                    )
                }

                composable(StudioRoutes.THUMBNAIL) {
                    ThumbnailCreatorScreen(
                        onBack = { navController.popBackStack() }
                    )
                }
            }
        }
    }
}
