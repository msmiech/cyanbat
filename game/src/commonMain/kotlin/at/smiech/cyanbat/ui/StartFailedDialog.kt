package at.smiech.cyanbat.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import at.smiech.cyanbat.resources.Res
import at.smiech.cyanbat.resources.button_ok
import at.smiech.cyanbat.resources.dialog_start_failed_text
import at.smiech.cyanbat.resources.dialog_start_failed_title
import org.jetbrains.compose.resources.stringResource

/** The widest the message is set: a few short lines rather than one long one. */
private val MESSAGE_WIDTH = 360.dp

/**
 * Says that the run just asked for could not be started, its files not having come, and that asking
 * again may do; see [MenuHost.startFailed]. OK is the only thing on it to choose, and Escape or
 * Back, or a tap outside, closes it too.
 */
@Composable
internal fun StartFailedDialog(onDismiss: () -> Unit) {
    Dialog(onDismissRequest = onDismiss) {
        val ok = remember { FocusRequester() }
        val okCursor = rememberCursorMark()
        MenuKeys(onBack = { onDismiss(); true }) {
            HomeCursor(ok)
            Surface(
                shape = MaterialTheme.shapes.large,
                modifier = Modifier.widthIn(max = MESSAGE_WIDTH),
            ) {
                Column(Modifier.padding(16.dp)) {
                    Text(
                        text = stringResource(Res.string.dialog_start_failed_title),
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Spacer(Modifier.height(12.dp))
                    Text(stringResource(Res.string.dialog_start_failed_text))
                    Spacer(Modifier.height(12.dp))
                    TextButton(
                        onClick = onDismiss,
                        modifier = Modifier.align(Alignment.End).focusRequester(ok)
                            .then(okCursor.modifier),
                        border = okCursor.border(),
                    ) {
                        Text(stringResource(Res.string.button_ok))
                    }
                }
            }
        }
    }
}
