package app.rozbudget.feature.settings

import androidx.test.ext.junit.runners.AndroidJUnit4
import app.rozbudget.core.designsystem.theme.RozBudgetTheme
import app.rozbudget.core.domain.AppInfo
import app.rozbudget.core.model.UserSettings
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w411dp-h891dp-xxhdpi")
class SettingsScreenshotTest {
    @Test fun settings() = listOf(false to "light", true to "dark").forEach { (dark, suffix) ->
        captureRoboImage("src/test/screenshots/settings_$suffix.png") {
            RozBudgetTheme(darkTheme = dark) {
                SettingsScreen(UserSettings(), AppInfo("0.1.0", 1, false, "app.rozbudget"), healthCheckRunning = false, actions = SettingsActions())
            }
        }
    }
}
