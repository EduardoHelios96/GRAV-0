package com.example.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Casino
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Tag
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.game.LocalGameStrings
import com.example.game.SeedCodec
import com.example.ui.theme.DeepSpace
import com.example.ui.theme.OrbitalCyan
import com.example.ui.theme.SingularityCoral
import com.example.ui.theme.SolarAmber
import com.example.ui.theme.SpaceBorder
import com.example.ui.theme.SpaceSurface
import com.example.ui.theme.SpaceSurfaceElevated
import com.example.ui.theme.StarWhite
import com.example.ui.theme.TelemetryMuted

/**
 * Copies a seed challenge code using native Android ClipboardManager (no deprecated Compose API).
 */
fun copySeedToClipboard(context: Context, seedCode: String, copiedMessage: String) {
    runCatching {
        val manager = context.getSystemService(ClipboardManager::class.java)
        manager?.setPrimaryClip(ClipData.newPlainText("GRAV-0 Seed", seedCode))
        Toast.makeText(context, "$seedCode · $copiedMessage", Toast.LENGTH_SHORT).show()
    }
}

/**
 * Compact seed badge pill (`GRAV-4F8A2C`) with one-tap Copy icon.
 * Safe at 360dp widths.
 */
@Composable
fun SeedCodePill(
    seedCode: String,
    bestScore: Int,
    onCopy: () -> Unit,
    onTapCode: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val copy = LocalGameStrings.current
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(50),
        color = SpaceSurface.copy(alpha = 0.86f),
        border = BorderStroke(1.dp, SolarAmber.copy(alpha = 0.65f))
    ) {
        Row(
            modifier = Modifier.padding(start = 10.dp, end = 4.dp, top = 2.dp, bottom = 2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = if (onTapCode != null) {
                    Modifier
                        .minimumInteractiveComponentSize()
                        .clickable(onClick = onTapCode)
                        .testTag("seed_code_open_dialog")
                } else {
                    Modifier
                }
            ) {
                Icon(
                    imageVector = Icons.Rounded.Tag,
                    contentDescription = null,
                    tint = SolarAmber,
                    modifier = Modifier.size(13.dp)
                )
                Spacer(modifier = Modifier.width(3.dp))
                Text(
                    text = seedCode,
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = SolarAmber,
                    maxLines = 1
                )
                if (bestScore > 0) {
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "${copy.seedBestPrefix} $bestScore",
                        style = MaterialTheme.typography.labelSmall,
                        color = TelemetryMuted,
                        maxLines = 1
                    )
                }
            }
            Box(
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .size(32.dp)
                    .clickable(onClick = onCopy)
                    .testTag("seed_copy_button"),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.ContentCopy,
                    contentDescription = copy.seedCopyDesc,
                    tint = OrbitalCyan,
                    modifier = Modifier.size(15.dp)
                )
            }
        }
    }
}

/**
 * Dialog allowing players to paste/type a GRAV-XXXXXX seed code or roll a random seed.
 */
@Composable
fun PlaySeedDialog(
    initialCode: String?,
    hasError: Boolean,
    onInputChanged: () -> Unit,
    onDismiss: () -> Unit,
    onSubmit: (String) -> Unit,
    onRandom: () -> Unit
) {
    val copy = LocalGameStrings.current
    var text by remember(initialCode) { mutableStateOf(initialCode ?: "") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SpaceSurfaceElevated,
        shape = RoundedCornerShape(22.dp),
        title = {
            Text(
                text = copy.seedDialogTitle,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = StarWhite
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = copy.seedDialogHint,
                    style = MaterialTheme.typography.bodyMedium,
                    color = TelemetryMuted
                )
                OutlinedTextField(
                    value = text,
                    onValueChange = {
                        text = it
                        onInputChanged()
                    },
                    singleLine = true,
                    placeholder = {
                        Text(
                            text = copy.seedInputPlaceholder,
                            style = MaterialTheme.typography.labelLarge,
                            color = TelemetryMuted.copy(alpha = 0.6f)
                        )
                    },
                    isError = hasError,
                    supportingText = if (hasError) {
                        {
                            Text(
                                text = copy.seedInvalidError,
                                style = MaterialTheme.typography.labelSmall,
                                color = SingularityCoral
                            )
                        }
                    } else null,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = OrbitalCyan,
                        unfocusedBorderColor = SpaceBorder,
                        errorBorderColor = SingularityCoral,
                        focusedTextColor = StarWhite,
                        unfocusedTextColor = StarWhite,
                        cursorColor = OrbitalCyan
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("seed_input_field")
                )
                OutlinedButton(
                    onClick = {
                        val generated = SeedCodec.encode(SeedCodec.randomSeed())
                        text = generated
                        onInputChanged()
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("seed_roll_random_button"),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, SolarAmber.copy(alpha = 0.65f))
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Casino,
                        contentDescription = null,
                        tint = SolarAmber,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = copy.seedRandom,
                        style = MaterialTheme.typography.labelLarge,
                        color = SolarAmber
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (text.isBlank()) {
                        onRandom()
                    } else {
                        onSubmit(text)
                    }
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = OrbitalCyan,
                    contentColor = DeepSpace
                ),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.testTag("seed_play_confirm_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.PlayArrow,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = copy.seedPlay,
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                )
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("seed_cancel_button")
            ) {
                Text(text = copy.seedCancel, color = TelemetryMuted)
            }
        }
    )
}
