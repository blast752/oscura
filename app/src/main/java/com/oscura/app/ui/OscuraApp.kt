package com.oscura.app.ui

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.oscura.app.R
import com.oscura.app.data.DocumentType
import com.oscura.app.ui.screens.FailureScreen
import com.oscura.app.ui.screens.HomeScreen
import com.oscura.app.ui.screens.ProcessingScreen
import com.oscura.app.ui.screens.ResultScreen
import com.oscura.app.ui.screens.ScanReviewScreen
import com.oscura.app.ui.theme.OscuraMotion

@Composable
fun OscuraApp(viewModel: RedactViewModel = viewModel()) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val state by viewModel.state.collectAsStateWithLifecycle()
    val config by viewModel.config.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    val pickDocument = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let(viewModel::onDocumentPicked)
    }
    val captureScanPage = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { success ->
        viewModel.onScanCaptured(success)
    }
    val pickGalleryPage = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let(viewModel::addGalleryPage)
    }
    val saveDocument = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("*/*")) { uri ->
        uri?.let(viewModel::saveTo)
    }

    LaunchedEffect(resources) {
        viewModel.messages.collect { messageRes ->
            snackbarHostState.showSnackbar(resources.getString(messageRes))
        }
    }

    Scaffold(snackbarHost = { SnackbarHost(snackbarHostState) }) { innerPadding ->
        AnimatedContent(
            targetState = state,
            modifier = Modifier.padding(innerPadding),
            transitionSpec = { OscuraMotion.screenTransition() },
            // Keyed by screen kind: in-screen state updates (progress ticks, new
            // thumbnails) must not re-run the screen transition.
            contentKey = { it::class },
            label = "screen",
        ) { current ->
            when (current) {
                is RedactUiState.Idle -> HomeScreen(
                    config = config,
                    onModeChange = viewModel::setMode,
                    onToggleType = viewModel::toggleType,
                    onSetAll = viewModel::setAllTypes,
                    onAddTerm = viewModel::addCustomTerm,
                    onRemoveTerm = viewModel::removeCustomTerm,
                    onPickDocument = { pickDocument.launch(DocumentType.PICKER_MIME_TYPES) },
                    onScanDocument = { captureScanPage.launch(viewModel.prepareScanCapture()) },
                )

                is RedactUiState.ScanReview -> ScanReviewScreen(
                    state = current,
                    onQuadCommitted = viewModel::updateScanQuad,
                    onSelectPage = viewModel::selectScanPage,
                    onRotate = viewModel::rotateScanPage,
                    onRemoveCurrentPage = { viewModel.removeScanPage(current.currentIndex) },
                    onSetFilter = viewModel::setScanFilter,
                    onSetFormat = viewModel::setScanFormat,
                    onAddPage = { captureScanPage.launch(viewModel.prepareScanCapture()) },
                    onAddGalleryPage = { pickGalleryPage.launch(arrayOf("image/*")) },
                    onConfirm = viewModel::confirmScan,
                    onDiscard = viewModel::discardScan,
                )

                is RedactUiState.Processing -> ProcessingScreen(current)

                is RedactUiState.Success -> ResultScreen(
                    state = current,
                    onSave = { viewModel.suggestedFileName?.let(saveDocument::launch) },
                    onShare = {
                        viewModel.shareIntent()?.let { intent ->
                            context.startActivity(
                                Intent.createChooser(intent, resources.getString(R.string.share_chooser)),
                            )
                        }
                    },
                    onNew = viewModel::reset,
                )

                is RedactUiState.Failure -> FailureScreen(current, onRetry = viewModel::reset)
            }
        }
    }
}
