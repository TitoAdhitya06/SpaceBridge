package com.example.spacebridgeapp.ui.components

import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import com.example.spacebridgeapp.ui.theme.SpaceBridgeTheme

@Composable
fun OrganicConfirmDialog(
    title: String,
    message: String,
    confirmLabel: String,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
    isDestructive: Boolean = false,
    dismissLabel: String? = "Batal",
) {
    val colors = SpaceBridgeTheme.colors
    val shapes = SpaceBridgeTheme.shapes

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.surface,
        shape = shapes.dialog,
        title = {
            Text(
                text = title,
                style = MaterialTheme.typography.headlineSmall,
                color = colors.textPrimary,
            )
        },
        text = {
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = colors.textSecondary,
            )
        },
        confirmButton = {
            if (dismissLabel != null) {
                Button(
                    onClick = onConfirm,
                    shape = CircleShape,
                    colors =
                        ButtonDefaults.buttonColors(
                            containerColor = if (isDestructive) colors.danger else colors.primary,
                            contentColor = colors.textOnAccent,
                        ),
                ) {
                    Text(text = confirmLabel, style = MaterialTheme.typography.labelLarge)
                }
            } else {
                TextButton(onClick = onConfirm) {
                    Text(
                        text = confirmLabel,
                        color = if (isDestructive) colors.danger else colors.primary,
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            }
        },
        dismissButton =
            dismissLabel?.let { label ->
                {
                    TextButton(onClick = onDismiss) {
                        Text(text = label, color = colors.textSecondary)
                    }
                }
            },
    )
}
