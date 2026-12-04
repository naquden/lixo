package se.lixo.app

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import se.lixo.app.ui.theme.LixoStrings

class PrivacyPolicyLinkTest {

    @Test
    fun privacyPolicyUrl_matchesHostedPlayStorePrivacyPage() {
        assertEquals("https://lixo-fd45d.web.app/privacy", LixoStrings.PRIVACY_POLICY_URL)
        assertTrue(LixoStrings.PARENT_PRIVACY_POLICY_BTN.isNotBlank())
    }
}
