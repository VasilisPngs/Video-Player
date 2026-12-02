package com.vasilispngs.videoplayer.ui

import android.view.View
import android.view.WindowManager
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.InputModeManager
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogWindowProvider
import com.vasilispngs.videoplayer.ui.theme.VideoPlayerTheme
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowWindowManagerGlobal
import org.robolectric.util.ReflectionHelpers
import org.robolectric.util.ReflectionHelpers.ClassParameter

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w960dp-h540dp-television")
class OptionDialogTest {
    @get:Rule
    val compose = createComposeRule()

    @Before
    fun enterKeyboardMode() {
        setTouchMode(false)
    }

    @After
    fun restoreTouchMode() {
        setTouchMode(true)
    }

    @Test
    fun everyOptionOfALongListIsReachableWithTheDpad() {
        val options = (1..8).map { "Option $it" }
        var dialogInput: InputModeManager? = null
        compose.setContent {
            VideoPlayerTheme {
                OptionDialog(
                    title = "Options",
                    options = options,
                    current = options.first(),
                    label = { option ->
                        dialogInput = LocalInputModeManager.current
                        option
                    },
                    onDismiss = {},
                    onSelect = {}
                )
            }
        }
        compose.runOnIdle { dialogInput!!.requestInputMode(InputMode.Keyboard) }
        compose.onNodeWithText(options.first()).requestFocus()
        options.drop(1).forEach { option ->
            compose.onNode(isFocused()).performKeyInput { pressKey(Key.DirectionDown) }
            compose.onNodeWithText(option).assertIsFocused().assertIsDisplayed()
        }
    }

    @Test
    fun focusesTheFirstOptionWhenNoneIsSelected() {
        compose.setContent {
            VideoPlayerTheme {
                OptionDialog(
                    title = "Audio",
                    options = listOf("Track 1", "Track 2"),
                    current = null,
                    label = { it.orEmpty() },
                    onDismiss = {},
                    onSelect = {}
                )
            }
        }

        compose.onNodeWithText("Track 1").assertIsFocused()
    }

    @Test
    fun focusesCancelWhenThereAreNoOptions() {
        compose.setContent {
            VideoPlayerTheme {
                OptionDialog<String?>(
                    title = "Audio",
                    options = emptyList(),
                    current = null,
                    label = { it.orEmpty() },
                    onDismiss = {},
                    onSelect = {}
                )
            }
        }

        compose.onNode(isFocused()).assertIsDisplayed()
    }

    @Test
    fun blursAndDimsBehindDialogsThroughTheDialogProperties() {
        val context = RuntimeEnvironment.getApplication()
        compose.setContent {
            VideoPlayerTheme {
                OptionDialog(
                    title = "Theme",
                    options = listOf("Light", "Dark"),
                    current = "Light",
                    label = { it },
                    onDismiss = {},
                    onSelect = {}
                )
            }
        }

        val dialog = compose.onNode(isDialog()).fetchSemanticsNode().root as View
        val attributes = (dialog.parent as DialogWindowProvider).window.attributes
        val blur = context.getSystemService(WindowManager::class.java).isCrossWindowBlurEnabled
        assertTrue(attributes.flags and WindowManager.LayoutParams.FLAG_BLUR_BEHIND != 0)
        assertEquals(with(Density(context)) { 15.dp.roundToPx() }, attributes.blurBehindRadius)
        assertEquals(if (blur) 0.2f else Color.Black.copy(alpha = 0.32f).alpha, attributes.dimAmount, 0f)
    }

    private fun setTouchMode(inTouchMode: Boolean) {
        ReflectionHelpers.callStaticMethod<Unit>(
            ShadowWindowManagerGlobal::class.java,
            "setInTouchMode",
            ClassParameter.from(Boolean::class.javaPrimitiveType, inTouchMode)
        )
    }
}
