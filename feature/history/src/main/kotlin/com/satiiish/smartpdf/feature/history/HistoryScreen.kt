package com.satiiish.smartpdf.feature.history

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.satiiish.smartpdf.core.common.Formatters
import com.satiiish.smartpdf.core.filemanager.SafFileManager
import com.satiiish.smartpdf.core.ui.DocumentItemCard
import com.satiiish.smartpdf.core.ui.EmptyStateView
import com.satiiish.smartpdf.core.ui.SmartPdfTopBar
import com.satiiish.smartpdf.domain.model.OperationHistoryRecord
import com.satiiish.smartpdf.domain.model.RecentDocument
import com.satiiish.smartpdf.domain.repository.DocumentHistoryRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class HistoryUiState(
    val recents: List<RecentDocument> = emptyList(),
    val favorites: List<RecentDocument> = emptyList(),
    val operations: List<OperationHistoryRecord> = emptyList()
)

@HiltViewModel
class HistoryViewModel @Inject constructor(
    private val historyRepository: DocumentHistoryRepository,
    val safFileManager: SafFileManager
) : ViewModel() {

    val uiState: StateFlow<HistoryUiState> = combine(
        historyRepository.observeRecentDocuments(),
        historyRepository.observeFavoriteDocuments(),
        historyRepository.observeOperationHistory()
    ) { recents, favorites, ops ->
        HistoryUiState(recents, favorites, ops)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), HistoryUiState())

    fun toggleFavorite(uriString: String) {
        viewModelScope.launch { historyRepository.toggleFavorite(uriString) }
    }

    fun clearHistory() {
        viewModelScope.launch { historyRepository.clearHistory() }
    }
}

@Composable
fun HistoryScreen(
    initialTab: Int = 0,
    onOpenPdf: (String) -> Unit,
    onNavigateBack: (() -> Unit)? = null,
    viewModel: HistoryViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var selectedTab by remember { mutableIntStateOf(initialTab.coerceIn(0, 2)) }
    val context = LocalContext.current

    Scaffold(
        topBar = {
            SmartPdfTopBar(
                title = "Documents & History",
                onNavigateBack = onNavigateBack,
                actions = {
                    if (state.recents.isNotEmpty() || state.operations.isNotEmpty()) {
                        IconButton(onClick = viewModel::clearHistory) {
                            Icon(Icons.Default.DeleteSweep, contentDescription = "Clear history")
                        }
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            TabRow(selectedTabIndex = selectedTab) {
                Tab(selected = selectedTab == 0, onClick = { selectedTab = 0 }, text = { Text("Recent") })
                Tab(selected = selectedTab == 1, onClick = { selectedTab = 1 }, text = { Text("Favorites") })
                Tab(selected = selectedTab == 2, onClick = { selectedTab = 2 }, text = { Text("Activity") })
            }

            when (selectedTab) {
                0 -> {
                    if (state.recents.isEmpty()) {
                        EmptyStateView(
                            icon = Icons.Default.History,
                            title = "No recent PDFs",
                            description = "Documents you open or create will appear here for quick access."
                        )
                    } else {
                        LazyColumn(
                            contentPadding = PaddingValues(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            items(state.recents, key = { it.uriString }) { doc ->
                                DocumentItemCard(
                                    displayName = doc.displayName,
                                    sizeBytes = doc.sizeBytes,
                                    pageCount = doc.pageCount,
                                    timestampMillis = doc.lastOpenedMillis,
                                    isFavorite = doc.isFavorite,
                                    onOpen = { onOpenPdf(doc.uriString) },
                                    onToggleFavorite = { viewModel.toggleFavorite(doc.uriString) }
                                )
                            }
                        }
                    }
                }

                1 -> {
                    if (state.favorites.isEmpty()) {
                        EmptyStateView(
                            icon = Icons.Default.FavoriteBorder,
                            title = "No favorites yet",
                            description = "Tap the heart icon on any recent document to pin it here."
                        )
                    } else {
                        LazyColumn(
                            contentPadding = PaddingValues(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            items(state.favorites, key = { it.uriString }) { doc ->
                                DocumentItemCard(
                                    displayName = doc.displayName,
                                    sizeBytes = doc.sizeBytes,
                                    pageCount = doc.pageCount,
                                    timestampMillis = doc.lastOpenedMillis,
                                    isFavorite = doc.isFavorite,
                                    onOpen = { onOpenPdf(doc.uriString) },
                                    onToggleFavorite = { viewModel.toggleFavorite(doc.uriString) }
                                )
                            }
                        }
                    }
                }

                2 -> {
                    if (state.operations.isEmpty()) {
                        EmptyStateView(
                            icon = Icons.Default.History,
                            title = "No operations recorded",
                            description = "Merged, split, compressed, scanned, or protected PDFs appear here."
                        )
                    } else {
                        LazyColumn(
                            contentPadding = PaddingValues(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            items(state.operations, key = { it.id }) { op ->
                                Card(onClick = { onOpenPdf(op.outputUriString) }) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(14.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(op.outputDisplayName, style = MaterialTheme.typography.titleMedium)
                                            Text(op.summary, style = MaterialTheme.typography.bodyMedium)
                                            Text(
                                                Formatters.formatDateTime(op.createdAtMillis),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        IconButton(onClick = {
                                            context.startActivity(viewModel.safFileManager.buildShareIntent(op.outputUriString))
                                        }) {
                                            Icon(Icons.Default.Share, contentDescription = "Share")
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
