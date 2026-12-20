package app.rozbudget.feature.settings

import app.rozbudget.core.domain.AppInfo
import com.google.common.truth.Truth.assertThat
import org.junit.Test

class FeedbackTest {
    private val app = AppInfo(versionName = "1.1.0", versionCode = 5, isDebug = false, applicationId = "app.rozbudget")

    @Test fun draftNamesTheBuildAndNothingElse() {
        assertThat(Feedback.ADDRESS).isEqualTo("hello@rozbudget.download")
        assertThat(Feedback.subject(app)).isEqualTo("Roz Budget 1.1.0 feedback")
        val body = Feedback.body(app, androidRelease = "16", sdk = 36)
        assertThat(body).isEqualTo("\n\n--\nRoz Budget 1.1.0 (5)\nAndroid 16 (API 36)\n")
    }
}
