package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

enum class WidthTier {
    COMPACT_NARROW, // < 360.dp (or tight font scaling)
    STANDARD,       // 360.dp .. 599.dp
    EXPANDED        // >= 600.dp
}

@Composable
fun rememberIsTightLayout(availableWidth: Dp, stackAtStandardWithLargeFont: Boolean = true): Boolean {
    val fontScale = LocalDensity.current.fontScale
    return availableWidth < 360.dp || (stackAtStandardWithLargeFont && availableWidth < 400.dp && fontScale >= 1.3f)
}

fun widthTierFor(availableWidth: Dp): WidthTier = when {
    availableWidth < 360.dp -> WidthTier.COMPACT_NARROW
    availableWidth < 600.dp -> WidthTier.STANDARD
    else -> WidthTier.EXPANDED
}

private val MasjidButtonShape = RoundedCornerShape(12.dp)
private val MasjidButtonPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp)

@Composable
fun MasjidPrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    isLoading: Boolean = false,
    height: Dp = 50.dp
) {
    Button(
        onClick = onClick,
        enabled = enabled && !isLoading,
        shape = MasjidButtonShape,
        contentPadding = MasjidButtonPadding,
        modifier = modifier.defaultMinSize(minHeight = height)
    ) {
        MasjidButtonContent(
            text = text,
            icon = icon,
            isLoading = isLoading,
            spinnerTint = MaterialTheme.colorScheme.onPrimary
        )
    }
}

@Composable
fun MasjidSecondaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    isLoading: Boolean = false,
    tonal: Boolean = false,
    height: Dp = 48.dp
) {
    if (tonal) {
        FilledTonalButton(
            onClick = onClick,
            enabled = enabled && !isLoading,
            shape = MasjidButtonShape,
            contentPadding = MasjidButtonPadding,
            modifier = modifier.defaultMinSize(minHeight = height)
        ) {
            MasjidButtonContent(
                text = text,
                icon = icon,
                isLoading = isLoading,
                spinnerTint = MaterialTheme.colorScheme.onSecondaryContainer
            )
        }
    } else {
        OutlinedButton(
            onClick = onClick,
            enabled = enabled && !isLoading,
            shape = MasjidButtonShape,
            contentPadding = MasjidButtonPadding,
            modifier = modifier.defaultMinSize(minHeight = height)
        ) {
            MasjidButtonContent(
                text = text,
                icon = icon,
                isLoading = isLoading,
                spinnerTint = MaterialTheme.colorScheme.primary
            )
        }
    }
}

@Composable
fun MasjidDestructiveButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    outlined: Boolean = true,
    height: Dp = 48.dp
) {
    if (outlined) {
        OutlinedButton(
            onClick = onClick,
            enabled = enabled,
            shape = MasjidButtonShape,
            contentPadding = MasjidButtonPadding,
            colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.65f)),
            modifier = modifier.defaultMinSize(minHeight = height)
        ) {
            MasjidButtonContent(
                text = text,
                icon = icon,
                isLoading = false,
                spinnerTint = MaterialTheme.colorScheme.error
            )
        }
    } else {
        Button(
            onClick = onClick,
            enabled = enabled,
            shape = MasjidButtonShape,
            contentPadding = MasjidButtonPadding,
            colors = ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.error,
                contentColor = MaterialTheme.colorScheme.onError
            ),
            modifier = modifier.defaultMinSize(minHeight = height)
        ) {
            MasjidButtonContent(
                text = text,
                icon = icon,
                isLoading = false,
                spinnerTint = MaterialTheme.colorScheme.onError
            )
        }
    }
}

@Composable
private fun RowScope.MasjidButtonContent(
    text: String,
    icon: ImageVector?,
    isLoading: Boolean,
    spinnerTint: androidx.compose.ui.graphics.Color
) {
    if (isLoading) {
        CircularProgressIndicator(
            modifier = Modifier.size(18.dp),
            color = spinnerTint,
            strokeWidth = 2.dp
        )
        Spacer(Modifier.width(8.dp))
    } else if (icon != null) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            modifier = Modifier.size(18.dp)
        )
        Spacer(Modifier.width(8.dp))
    }
    Text(
        text = text,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
        textAlign = TextAlign.Center,
        style = MaterialTheme.typography.labelLarge
    )
}

/**
 * Pairs two items side-by-side at >=360dp (normal font) and stacks them vertically below 360dp
 * or on narrow screens with large system font scaling.
 */
@Composable
fun ResponsivePairLayout(
    modifier: Modifier = Modifier,
    spacing: Dp = 10.dp,
    first: @Composable (Modifier) -> Unit,
    second: @Composable (Modifier) -> Unit
) {
    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        val stack = rememberIsTightLayout(maxWidth)
        if (stack) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(spacing)
            ) {
                first(Modifier.fillMaxWidth())
                second(Modifier.fillMaxWidth())
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(spacing),
                verticalAlignment = Alignment.CenterVertically
            ) {
                first(Modifier.weight(1f))
                second(Modifier.weight(1f))
            }
        }
    }
}

@Composable
fun SegmentedViewToggle(
    leftLabel: String,
    leftIcon: ImageVector,
    leftSelected: Boolean,
    onLeftClick: () -> Unit,
    rightLabel: String,
    rightIcon: ImageVector,
    rightSelected: Boolean,
    onRightClick: () -> Unit,
    leftModifier: Modifier = Modifier,
    rightModifier: Modifier = Modifier,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            SegmentedSegmentItem(
                label = leftLabel,
                icon = leftIcon,
                selected = leftSelected,
                onClick = onLeftClick,
                modifier = leftModifier.weight(1f)
            )
            SegmentedSegmentItem(
                label = rightLabel,
                icon = rightIcon,
                selected = rightSelected,
                onClick = onRightClick,
                modifier = rightModifier.weight(1f)
            )
        }
    }
}

@Composable
private fun SegmentedSegmentItem(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val bg = if (selected) MaterialTheme.colorScheme.primary else androidx.compose.ui.graphics.Color.Transparent
    val fg = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant
    Surface(
        onClick = onClick,
        color = bg,
        shape = RoundedCornerShape(9.dp),
        modifier = modifier.defaultMinSize(minHeight = 44.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = fg,
                modifier = Modifier.size(18.dp)
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = label,
                color = fg,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
