package com.satiiish.smartpdf.monetization.consent

import android.app.Activity
import android.content.Context
import com.google.android.ump.ConsentInformation
import com.google.android.ump.ConsentRequestParameters
import com.google.android.ump.UserMessagingPlatform
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

data class ConsentUiState(
    val canRequestAds: Boolean = false,
    val isPrivacyOptionsRequired: Boolean = false,
    val lastError: String? = null
)

@Singleton
class ConsentManager @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val consentInformation: ConsentInformation by lazy {
        UserMessagingPlatform.getConsentInformation(context)
    }

    private val _consentState = MutableStateFlow(
        ConsentUiState(
            canRequestAds = runCatching { consentInformation.canRequestAds() }.getOrDefault(false),
            isPrivacyOptionsRequired = runCatching {
                consentInformation.privacyOptionsRequirementStatus ==
                    ConsentInformation.PrivacyOptionsRequirementStatus.REQUIRED
            }.getOrDefault(false)
        )
    )
    val consentState: StateFlow<ConsentUiState> = _consentState.asStateFlow()

    fun gatherConsent(activity: Activity, onCompleted: () -> Unit = {}) {
        val params = ConsentRequestParameters.Builder()
            .setTagForUnderAgeOfConsent(false)
            .build()

        consentInformation.requestConsentInfoUpdate(
            activity,
            params,
            {
                UserMessagingPlatform.loadAndShowConsentFormIfRequired(activity) { formError ->
                    updateState(formError?.message)
                    onCompleted()
                }
            },
            { requestError ->
                updateState(requestError.message)
                onCompleted()
            }
        )
    }

    fun showPrivacyOptionsForm(activity: Activity, onDismissed: (String?) -> Unit = {}) {
        UserMessagingPlatform.showPrivacyOptionsForm(activity) { formError ->
            updateState(formError?.message)
            onDismissed(formError?.message)
        }
    }

    private fun updateState(error: String?) {
        _consentState.value = ConsentUiState(
            canRequestAds = runCatching { consentInformation.canRequestAds() }.getOrDefault(false),
            isPrivacyOptionsRequired = runCatching {
                consentInformation.privacyOptionsRequirementStatus ==
                    ConsentInformation.PrivacyOptionsRequirementStatus.REQUIRED
            }.getOrDefault(false),
            lastError = error
        )
    }
}
