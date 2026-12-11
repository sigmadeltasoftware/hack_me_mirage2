package be.sigmadelta.solwallet

import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.core.view.WindowCompat
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MainActivityTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    @Test fun systemBarsUseLightIconsOverTheDarkScreen() {
        rule.runOnUiThread {
            val window = rule.activity.window
            val bars = WindowCompat.getInsetsController(window, window.decorView)
            assertFalse("status bar icons are dark", bars.isAppearanceLightStatusBars)
            assertFalse("navigation bar icons are dark", bars.isAppearanceLightNavigationBars)
        }
    }
}
