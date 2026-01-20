package com.image2pdf.app.ui.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.NavBackStackEntry
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.image2pdf.app.viewmodel.DocumentViewModel
import com.image2pdf.app.PixScanApplication
import com.image2pdf.app.ui.screens.*
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect

/**
 * Navigation routes for the app.
 */
object Routes {
    const val ONBOARDING = "onboarding"
    const val HOME = "home"
    const val CAMERA = "camera"
    const val EDIT_STACK = "edit_stack"
    const val CROP_EDITOR = "crop_editor/{pageIndex}"
    const val EXPORT = "export"
    const val EXPORT_PROGRESS = "export_progress"
    const val EXPORT_SUCCESS = "export_success/{filePath}"
    const val SETTINGS = "settings"
    const val PURCHASE = "purchase"
    const val COMPRESS_OPTIONS = "compress_options/{uri}"

    fun cropEditor(pageIndex: Int) = "crop_editor/$pageIndex"
    fun exportSuccess(filePath: String) = "export_success/${filePath.replace("/", "|")}"
    fun compressOptions(uri: android.net.Uri): String {
        val encoded = java.net.URLEncoder.encode(uri.toString(), java.nio.charset.StandardCharsets.UTF_8.toString())
        return "compress_options/$encoded"
    }
}

/**
 * Main navigation host for the app.
 */
@Composable
fun PixScanNavHost(
    navController: NavHostController = rememberNavController(),
    startDestination: String = Routes.HOME
) {
    // Shared ViewModel across all screens
    val documentViewModel: DocumentViewModel = viewModel()
    val context = LocalContext.current
    val adManager = remember { (context.applicationContext as PixScanApplication).adManager }
    
    val prefs = remember { com.image2pdf.utils.PreferencesManager(context) }
    val billingManager = remember { (context.applicationContext as PixScanApplication).billingManager }
    val purchaseState by billingManager.purchaseState.collectAsState()

    // Sync premium state globally
    LaunchedEffect(purchaseState) {
        if (purchaseState is com.image2pdf.billing.PurchaseState.Purchased) {
            prefs.isPremium = true
        }
    }

    fun showAdAndProceed(action: () -> Unit) {
        // Skip ads for premium users
        if (prefs.isPremium) {
            action()
            return
        }
        
        val activity = context as? android.app.Activity
        if (activity != null) {
            adManager.showInterstitial(activity) {
                action()
            }
        } else {
            action()
        }
    }

    NavHost(
        navController = navController,
        startDestination = startDestination
    ) {
        // Onboarding
        composable(Routes.ONBOARDING) {
            OnboardingScreen(
                onComplete = {
                    navController.navigate(Routes.HOME) {
                        popUpTo(Routes.ONBOARDING) { inclusive = true }
                    }
                }
            )
        }

        // Home
        composable(Routes.HOME) {
            // val context = LocalContext.current // Use outer context
            
            // Gallery picker for Home screen
            val galleryLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
                contract = androidx.activity.result.contract.ActivityResultContracts.PickMultipleVisualMedia(50)
            ) { uris: List<android.net.Uri> ->
                if (uris.isNotEmpty()) {
                    documentViewModel.addPagesFromGallery(uris)
                    navController.navigate(Routes.EDIT_STACK) {
                        popUpTo(Routes.HOME)
                    }
                }
            }
            
            // Import PDF launcher
            val importPdfLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
                contract = androidx.activity.result.contract.ActivityResultContracts.OpenDocument()
            ) { uri: android.net.Uri? ->
                if (uri != null) {
                    android.widget.Toast.makeText(context, "Importing PDF...", android.widget.Toast.LENGTH_SHORT).show()
                    documentViewModel.importPdf(
                        uri = uri,
                        onComplete = {
                            navController.navigate(Routes.EDIT_STACK) {
                                popUpTo(Routes.HOME)
                            }
                        },
                        onError = { error ->
                            android.widget.Toast.makeText(context, error, android.widget.Toast.LENGTH_LONG).show()
                        }
                    )
                }
            }
            
            // Merge PDF launcher
            val mergePdfLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
                contract = androidx.activity.result.contract.ActivityResultContracts.OpenMultipleDocuments()
            ) { uris: List<android.net.Uri> ->
                if (uris.isNotEmpty()) {
                    if (uris.size < 2) {
                        android.widget.Toast.makeText(context, "Select at least 2 files", android.widget.Toast.LENGTH_SHORT).show()
                    } else {
                        android.widget.Toast.makeText(context, "Merging PDFs...", android.widget.Toast.LENGTH_SHORT).show()
                        documentViewModel.mergePdfs(
                            uris = uris,
                            onComplete = { filePath ->
                                navController.navigate(Routes.exportSuccess(filePath))
                            },
                            onError = { error ->
                                android.widget.Toast.makeText(context, error, android.widget.Toast.LENGTH_LONG).show()
                            }
                        )
                    }
                }
            }

            // PDF to JPG launcher
            val pdfToJpgLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
                contract = androidx.activity.result.contract.ActivityResultContracts.OpenDocument()
            ) { uri: android.net.Uri? ->
                if (uri != null) {
                    android.widget.Toast.makeText(context, "Converting to JPG...", android.widget.Toast.LENGTH_SHORT).show()
                    documentViewModel.convertPdfToJpg(
                        uri = uri,
                        onComplete = { count ->
                            android.widget.Toast.makeText(context, "Saved $count images to Pictures/PixScan", android.widget.Toast.LENGTH_LONG).show()
                        },
                        onError = { error ->
                            android.widget.Toast.makeText(context, error, android.widget.Toast.LENGTH_LONG).show()
                        }
                    )
                }
            }

            // Compress launcher
            val compressPdfLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
                contract = androidx.activity.result.contract.ActivityResultContracts.OpenDocument()
            ) { uri: android.net.Uri? ->
                if (uri != null) {
                    navController.navigate(Routes.compressOptions(uri))
                }
            }

            HomeScreen(
                onCameraClick = { showAdAndProceed { navController.navigate(Routes.CAMERA) } },
                onGalleryClick = { showAdAndProceed { galleryLauncher.launch(androidx.activity.result.contract.ActivityResultContracts.PickVisualMediaRequest(androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia.ImageOnly)) } },
                onSettingsClick = { navController.navigate(Routes.SETTINGS) },
                onRecentPdfClick = { pdf ->
                    try {
                        val file = pdf.file
                        val uri = androidx.core.content.FileProvider.getUriForFile(
                            context,
                            "${context.packageName}.fileprovider",
                            file
                        )
                        val openIntent = android.content.Intent(android.content.Intent.ACTION_VIEW).apply {
                            setDataAndType(uri, "application/pdf")
                            addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        }
                        context.startActivity(openIntent)
                    } catch (e: Exception) {
                        e.printStackTrace()
                    }
                },
                onQuickAction = { action ->
                    showAdAndProceed {
                        when (action) {
                            "Image to PDF" -> galleryLauncher.launch(androidx.activity.result.contract.ActivityResultContracts.PickVisualMediaRequest(androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia.ImageOnly))
                            "Smart Scan" -> navController.navigate(Routes.CAMERA)
                            "Compress PDF" -> compressPdfLauncher.launch(arrayOf("application/pdf"))
                            "Merge PDF" -> mergePdfLauncher.launch(arrayOf("application/pdf"))
                        }
                    }
                }
            )
        }

        // Camera
        composable(Routes.CAMERA) {
            CameraScreen(
                viewModel = documentViewModel,
                onImagesCaptured = {
                    navController.navigate(Routes.EDIT_STACK) {
                        popUpTo(Routes.HOME)
                    }
                },
                onGalleryClick = { navController.navigate(Routes.EDIT_STACK) },
                onBack = { navController.popBackStack() }
            )
        }

        // Edit Stack
        composable(Routes.EDIT_STACK) {
            EditStackScreen(
                viewModel = documentViewModel,
                onCropPage = { index -> navController.navigate(Routes.cropEditor(index)) },
                onNext = { navController.navigate(Routes.EXPORT) },
                onAddFromCamera = { navController.navigate(Routes.CAMERA) },
                onBack = { navController.popBackStack() }
            )
        }

        // Crop Editor
        composable(
            route = Routes.CROP_EDITOR,
            arguments = listOf(navArgument("pageIndex") { type = NavType.IntType })
        ) { backStackEntry: NavBackStackEntry ->
            val pageIndex = backStackEntry.arguments?.getInt("pageIndex") ?: 0
            CropEditorScreen(
                viewModel = documentViewModel,
                pageIndex = pageIndex,
                onApply = {
                    // Note: CropEditorScreen already calls applyCrop() in saveCrop()
                    navController.popBackStack()
                },
                onBack = { navController.popBackStack() }
            )
        }

        // Export Settings
        composable(Routes.EXPORT) {
            ExportScreen(
                viewModel = documentViewModel,
                onExport = { navController.navigate(Routes.EXPORT_PROGRESS) },
                onPurchase = { navController.navigate(Routes.PURCHASE) },
                onBack = { navController.popBackStack() },
                onInterstitialAd = { next -> showAdAndProceed(next) }
            )
        }

        // Export Progress
        composable(Routes.EXPORT_PROGRESS) {
            ExportProgressScreen(
                viewModel = documentViewModel,
                onComplete = { filePath ->
                    navController.navigate(Routes.exportSuccess(filePath)) {
                        popUpTo(Routes.HOME)
                    }
                },
                onCancel = { navController.popBackStack() }
            )
        }

        // Export Success
        composable(
            route = Routes.EXPORT_SUCCESS,
            arguments = listOf(navArgument("filePath") { type = NavType.StringType })
        ) { backStackEntry: NavBackStackEntry ->
            val filePath = backStackEntry.arguments?.getString("filePath")?.replace("|", "/") ?: ""
            ExportSuccessScreen(
                filePath = filePath,
                onShare = {
                    val file = java.io.File(filePath)
                    if (file.exists()) {
                        val uri = androidx.core.content.FileProvider.getUriForFile(
                            context,
                            "${context.packageName}.fileprovider",
                            file
                        )
                        val intent = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                            type = "application/pdf"
                            putExtra(android.content.Intent.EXTRA_STREAM, uri)
                            addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        }
                        context.startActivity(android.content.Intent.createChooser(intent, "Share PDF"))
                    }
                },
                onOpen = {
                    val file = java.io.File(filePath)
                    if (file.exists()) {
                        val uri = androidx.core.content.FileProvider.getUriForFile(
                            context,
                            "${context.packageName}.fileprovider",
                            file
                        )
                        val intent = android.content.Intent(android.content.Intent.ACTION_VIEW).apply {
                            setDataAndType(uri, "application/pdf")
                            addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        }
                        try {
                            context.startActivity(intent)
                        } catch (e: Exception) {
                            android.widget.Toast.makeText(context, "No PDF viewer found", android.widget.Toast.LENGTH_SHORT).show()
                        }
                    }
                },
                onCreateAnother = {
                    documentViewModel.clearDocument()
                    navController.navigate(Routes.HOME) {
                        popUpTo(Routes.HOME) { inclusive = true }
                    }
                }
            )
        }

        // Settings
        composable(Routes.SETTINGS) {
            SettingsScreen(
                onBack = { navController.popBackStack() },
                onPurchase = { navController.navigate(Routes.PURCHASE) }
            )
        }

    // Purchase Modal
        composable(Routes.PURCHASE) {
            PurchaseScreen(
                onComplete = { navController.popBackStack() },
                onCancel = { navController.popBackStack() }
            )
        }

        // Compress Options
        composable(
            route = Routes.COMPRESS_OPTIONS,
            arguments = listOf(navArgument("uri") { type = NavType.StringType })
        ) { backStackEntry: NavBackStackEntry ->
            val uriString = backStackEntry.arguments?.getString("uri") ?: ""
            val uri = android.net.Uri.parse(uriString)
            
            CompressOptionsScreen(
                uri = uri,
                viewModel = documentViewModel,
                onCompress = { quality ->
                    documentViewModel.compressPdf(
                        uri = uri,
                        quality = quality,
                        onComplete = { filePath: String ->
                            navController.navigate(Routes.exportSuccess(filePath)) {
                                popUpTo(Routes.HOME) // Clear back stack including compress options
                            }
                        },
                        onError = { error: String ->
                            android.widget.Toast.makeText(context, error, android.widget.Toast.LENGTH_LONG).show()
                            navController.popBackStack()
                        }
                    )
                },
                onBack = { navController.popBackStack() }
            )
        }
    }
}
