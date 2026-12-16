package com.smartstudy.keyboard

import android.content.Context
import android.view.inputmethod.InputMethodManager
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.smartstudy.keyboard.ui.EditClipActivity
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Smoke test for on-device runs (requires a device/emulator):
 * enables the IME via shell, verifies the InputMethodManager registers it,
 * then opens an editing field. Full typing-through-IME checks are in the
 * manual checklist in the test report.
 */
@RunWith(AndroidJUnit4::class)
class ImeSmokeTest {

    @Test
    fun imeIsRegisteredAndCanBeEnabled() {
        val instr = InstrumentationRegistry.getInstrumentation()
        val automation = instr.uiAutomation
        automation.executeShellCommand("ime enable com.smartstudy.keyboard.debug/com.smartstudy.keyboard.ime.SmartImeService").close()
        automation.executeShellCommand("ime enable com.smartstudy.keyboard/com.smartstudy.keyboard.ime.SmartImeService").close()
        val imm = instr.targetContext.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
        val enabled = imm.enabledInputMethodList.any { it.packageName.startsWith("com.smartstudy.keyboard") }
        assertTrue("IME should be registered with the system", enabled)
    }

    @Test
    fun editFieldOpens() {
        ActivityScenario.launch(EditClipActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                assertTrue(activity.findViewById<android.widget.EditText>(R.id.editContent) != null)
            }
        }
    }
}
