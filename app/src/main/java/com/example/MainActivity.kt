package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.TouchApp
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ui.AppScreen
import com.example.ui.ProtectorViewModel
import com.example.ui.screens.AddEditProtectorScreen
import com.example.ui.screens.ProtectorDetailScreen
import com.example.ui.screens.ProtectorListScreen
import com.example.ui.theme.ScreenProtectorTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            ScreenProtectorTheme {
                ScreenProtectorApp()
            }
        }
    }
}

@Composable
private fun ScreenProtectorApp(
    viewModel: ProtectorViewModel = viewModel(),
) {
    val currentResources by rememberUpdatedState(LocalResources.current)
    val currentScreen by viewModel.currentScreen.collectAsStateWithLifecycle()
    val listUiState by viewModel.listUiState.collectAsStateWithLifecycle()
    val selectedProtector by viewModel.selectedProtector.collectAsStateWithLifecycle()
    val selectedDetailId by viewModel.selectedDetailId.collectAsStateWithLifecycle()
    val formState by viewModel.formState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(Unit) {
        viewModel.messages.collect { message ->
            val text = if (message.formatArg != null) {
                currentResources.getString(message.textRes, message.formatArg)
            } else {
                currentResources.getString(message.textRes)
            }
            snackbarHostState.showSnackbar(text)
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        contentWindowInsets = androidx.compose.foundation.layout.WindowInsets(0, 0, 0, 0),
    ) { innerPadding ->
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .background(MaterialTheme.colorScheme.background),
        ) {
            val isExpanded = maxWidth >= 840.dp

            if (isExpanded) {
                // Canonical List-Detail split pane for tablets / foldables
                Row(modifier = Modifier.fillMaxSize()) {
                    ProtectorListScreen(
                        uiState = listUiState,
                        selectedId = selectedDetailId,
                        onSearchChange = viewModel::onSearchQueryChange,
                        onTypeSelected = viewModel::onTypeSelected,
                        onToggleLowStock = viewModel::onToggleLowStock,
                        onSortChange = viewModel::onSortChange,
                        onResetFilters = viewModel::resetFilters,
                        onItemClick = { id -> viewModel.openDetail(id, navigateScreen = false) },
                        onAddClick = viewModel::openAddScreen,
                        modifier = Modifier
                            .width(380.dp)
                            .fillMaxHeight(),
                    )

                    VerticalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                    ) {
                        Crossfade(
                            targetState = currentScreen is AppScreen.AddEdit,
                            label = "expanded_pane_transition",
                        ) { isEditing ->
                            if (isEditing) {
                                AddEditProtectorScreen(
                                    formState = formState,
                                    onTitleChange = viewModel::updateTitle,
                                    onCodeChange = viewModel::updateCode,
                                    onShelfChange = viewModel::updateShelfLocation,
                                    onTypeSelected = viewModel::updateType,
                                    onNotesChange = viewModel::updateNotes,
                                    onAdjustStock = viewModel::adjustFormStock,
                                    onPhoneInputChange = viewModel::updatePhoneInput,
                                    onBrandPrefixClick = viewModel::appendBrandPrefix,
                                    onCommitPhones = viewModel::commitPhoneInput,
                                    onRemovePhone = viewModel::removeDraftPhone,
                                    onCreateCameraUri = viewModel::createCameraUri,
                                    onPhotoSelected = viewModel::onPhotoSelected,
                                    onCameraUnavailable = viewModel::onCameraUnavailable,
                                    onRemovePhoto = viewModel::removeFormPhoto,
                                    onSave = { viewModel.saveForm(navigateToDetailAfterSave = false) },
                                    onCancel = { viewModel.cancelAddEdit(returnToDetail = false) },
                                )
                            } else {
                                val detailItem = selectedProtector
                                if (detailItem != null) {
                                    ProtectorDetailScreen(
                                        item = detailItem,
                                        showBackButton = false,
                                        onBack = {},
                                        onEdit = { viewModel.openEditScreen(detailItem.protector.id) },
                                        onDelete = {
                                            viewModel.deleteProtector(detailItem, returnToList = false)
                                        },
                                        onAdjustStock = { delta ->
                                            viewModel.adjustStock(detailItem.protector.id, delta)
                                        },
                                    )
                                } else {
                                    ExpandedDetailPlaceholder()
                                }
                            }
                        }
                    }
                }
            } else {
                // Single-pane navigation for phones
                Crossfade(
                    targetState = currentScreen,
                    label = "screen_transition",
                ) { screen ->
                    when (screen) {
                        is AppScreen.List -> {
                            ProtectorListScreen(
                                uiState = listUiState,
                                selectedId = null,
                                onSearchChange = viewModel::onSearchQueryChange,
                                onTypeSelected = viewModel::onTypeSelected,
                                onToggleLowStock = viewModel::onToggleLowStock,
                                onSortChange = viewModel::onSortChange,
                                onResetFilters = viewModel::resetFilters,
                                onItemClick = { id ->
                                    viewModel.openDetail(id, navigateScreen = true)
                                },
                                onAddClick = viewModel::openAddScreen,
                            )
                        }

                        is AppScreen.Detail -> {
                            val detailItem = selectedProtector
                            if (detailItem != null) {
                                ProtectorDetailScreen(
                                    item = detailItem,
                                    showBackButton = true,
                                    onBack = viewModel::navigateBackFromDetail,
                                    onEdit = { viewModel.openEditScreen(detailItem.protector.id) },
                                    onDelete = {
                                        viewModel.deleteProtector(detailItem, returnToList = true)
                                    },
                                    onAdjustStock = { delta ->
                                        viewModel.adjustStock(detailItem.protector.id, delta)
                                    },
                                )
                            } else {
                                Box(
                                    modifier = Modifier.fillMaxSize(),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    androidx.compose.material3.CircularProgressIndicator()
                                }
                            }
                        }

                        is AppScreen.AddEdit -> {
                            AddEditProtectorScreen(
                                formState = formState,
                                onTitleChange = viewModel::updateTitle,
                                onCodeChange = viewModel::updateCode,
                                onShelfChange = viewModel::updateShelfLocation,
                                onTypeSelected = viewModel::updateType,
                                onNotesChange = viewModel::updateNotes,
                                onAdjustStock = viewModel::adjustFormStock,
                                onPhoneInputChange = viewModel::updatePhoneInput,
                                onBrandPrefixClick = viewModel::appendBrandPrefix,
                                onCommitPhones = viewModel::commitPhoneInput,
                                onRemovePhone = viewModel::removeDraftPhone,
                                onCreateCameraUri = viewModel::createCameraUri,
                                onPhotoSelected = viewModel::onPhotoSelected,
                                onCameraUnavailable = viewModel::onCameraUnavailable,
                                onRemovePhoto = viewModel::removeFormPhoto,
                                onSave = { viewModel.saveForm(navigateToDetailAfterSave = true) },
                                onCancel = { viewModel.cancelAddEdit(returnToDetail = true) },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ExpandedDetailPlaceholder() {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(
            imageVector = Icons.Outlined.TouchApp,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
            modifier = Modifier.size(48.dp),
        )
        Spacer(modifier = Modifier.height(12.dp))
        Text(
            text = stringResource(R.string.select_protector_placeholder),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}
