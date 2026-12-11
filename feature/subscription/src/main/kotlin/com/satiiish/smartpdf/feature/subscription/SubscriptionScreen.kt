package com.satiiish.smartpdf.feature.subscription

import android.app.Activity
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.WorkspacePremium
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.satiiish.smartpdf.core.common.Formatters
import com.satiiish.smartpdf.core.ui.ErrorMessageCard
import com.satiiish.smartpdf.core.ui.SmartPdfTopBar
import com.satiiish.smartpdf.domain.model.BillingConstants
import com.satiiish.smartpdf.domain.model.EntitlementState
import com.satiiish.smartpdf.domain.repository.EntitlementRepository
import com.satiiish.smartpdf.monetization.billing.BillingFlowState
import com.satiiish.smartpdf.monetization.billing.PlayBillingManager
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class SubscriptionUiState(
    val entitlement: EntitlementState = EntitlementState(),
    val billingState: BillingFlowState = BillingFlowState.Idle
)

@HiltViewModel
class SubscriptionViewModel @Inject constructor(
    private val entitlementRepository: EntitlementRepository,
    val billingManager: PlayBillingManager
) : ViewModel() {

    val uiState: StateFlow<SubscriptionUiState> = combine(
        entitlementRepository.observeEntitlement(),
        billingManager.billingState
    ) { entitlement, billing ->
        SubscriptionUiState(entitlement, billing)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), SubscriptionUiState())

    fun initBilling() {
        billingManager.connectAndQuerySubscription()
    }

    fun syncEntitlement() {
        viewModelScope.launch { entitlementRepository.refreshFromBackend() }
    }
}

@Composable
fun SubscriptionScreen(
    onNavigateBack: () -> Unit,
    viewModel: SubscriptionViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current

    LaunchedEffect(Unit) {
        viewModel.initBilling()
        viewModel.syncEntitlement()
    }

    Scaffold(
        topBar = {
            SmartPdfTopBar(title = "PDFHelperr Premium", onNavigateBack = onNavigateBack)
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
            ) {
                Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Icon(
                            Icons.Default.WorkspacePremium,
                            contentDescription = null,
                            modifier = Modifier.size(32.dp),
                            tint = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Text(
                            text = if (state.entitlement.isPremium) "Premium Active" else "Upgrade to PDFHelperr Premium",
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                    Text(
                        "• 100% Ad-free PDF reading, scanning, editing & management\n" +
                            "• Auto-renewing monthly plan (${BillingConstants.SUBSCRIPTION_PRODUCT_ID})\n" +
                            "• Backend-verified entitlement across reinstalls via Restore Purchases",
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                    if (state.entitlement.isPremium && state.entitlement.expiryTimeMillis != null) {
                        Text(
                            "Status: ${state.entitlement.status.name} • Renews/Expires ${Formatters.formatDateTime(state.entitlement.expiryTimeMillis!!)}",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                }
            }

            when (val b = state.billingState) {
                is BillingFlowState.Connecting, is BillingFlowState.VerifyingWithBackend -> {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(24.dp))
                        Text(
                            if (b is BillingFlowState.VerifyingWithBackend)
                                "Verifying purchase with backend server..."
                            else "Connecting to Google Play..."
                        )
                    }
                }

                is BillingFlowState.PendingPurchase -> {
                    Card {
                        Text(
                            "Your payment is pending confirmation in Google Play. Premium will unlock automatically once payment settles.",
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                }

                is BillingFlowState.VerifiedActive -> {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Default.CheckCircle, contentDescription = null, tint = MaterialTheme.colorScheme.tertiary)
                        Text("Subscription verified and active!", style = MaterialTheme.typography.titleMedium)
                    }
                }

                is BillingFlowState.ProductUnavailable -> {
                    ErrorMessageCard(
                        "Monthly subscription (${BillingConstants.SUBSCRIPTION_PRODUCT_ID}) is not yet active on this Play Store track."
                    )
                }

                is BillingFlowState.Error -> {
                    ErrorMessageCard(b.message)
                }

                else -> Unit
            }

            if (!state.entitlement.isPremium) {
                val offer = (state.billingState as? BillingFlowState.ProductReady)?.offer
                Button(
                    onClick = {
                        val activity = context as? Activity
                        if (activity != null) {
                            viewModel.billingManager.launchPurchase(activity)
                        }
                    },
                    enabled = offer != null,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        if (offer != null) "Subscribe Monthly — ${offer.formattedPrice}"
                        else "Subscribe Monthly (${BillingConstants.SUBSCRIPTION_BASE_PLAN_ID})"
                    )
                }
            }

            OutlinedButton(
                onClick = { viewModel.billingManager.restorePurchases() },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Restore Purchases")
            }

            Text(
                "Subscriptions auto-renew monthly via Google Play unless canceled at least 24 hours before the end of the current billing period.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
