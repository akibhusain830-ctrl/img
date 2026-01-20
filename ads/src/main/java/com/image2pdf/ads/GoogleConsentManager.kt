package com.image2pdf.ads

import android.app.Activity
import android.content.Context
import com.google.android.ump.ConsentDebugSettings
import com.google.android.ump.ConsentRequestParameters
import com.google.android.ump.UserMessagingPlatform

class GoogleConsentManager(private val context: Context) {
    private val consentInformation = UserMessagingPlatform.getConsentInformation(context)

    fun isPrivacyOptionsRequired(): Boolean {
        return consentInformation.privacyOptionsRequirementStatus ==
                com.google.android.ump.ConsentInformation.PrivacyOptionsRequirementStatus.REQUIRED
    }

    fun gatherConsent(
        activity: Activity,
        onConsentGathered: (canRequestAds: Boolean) -> Unit
    ) {
        val params = ConsentRequestParameters.Builder()
            .setTagForUnderAgeOfConsent(false)
            .build()

        consentInformation.requestConsentInfoUpdate(
            activity,
            params,
            {
                UserMessagingPlatform.loadAndShowConsentFormIfRequired(activity) { formError ->
                    // Consent gathering complete.
                    onConsentGathered(consentInformation.canRequestAds())
                }
            },
            { requestConsentError ->
                // Consent gathering failed.
                onConsentGathered(consentInformation.canRequestAds())
            }
        )
    }

    fun showPrivacyOptionsForm(
        activity: Activity,
        onDismissed: (Boolean) -> Unit
    ) {
        UserMessagingPlatform.showPrivacyOptionsForm(activity) { formError ->
            onDismissed(formError == null)
        }
    }
}
