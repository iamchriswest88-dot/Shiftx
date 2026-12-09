package com.example.shift.ui.components

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.shift.theme.MicroLabelStyle

/**
 * The "V" that marks a ride done indoors — on the activity list, and against each
 * virtual time on a segment leaderboard.
 *
 * Outlined and neutral rather than filled in the accent: it is a note about where
 * the ride happened, and should not compete with the accent that marks a personal
 * best. Colours come from the theme so it sits correctly on both the warm cards of
 * the activity list and the Material surfaces of the segment page.
 */
@Composable
fun VirtualBadge(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .semantics { contentDescription = "Virtual ride" }
            .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(4.dp))
            .padding(horizontal = 4.dp, vertical = 1.dp)
    ) {
        Text(
            text = "V",
            // MicroLabelStyle tracks wide for uppercase runs; on a single letter that
            // trailing space would push the glyph off centre in its box.
            style = MicroLabelStyle.copy(fontWeight = FontWeight.Bold, letterSpacing = 0.sp),
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
