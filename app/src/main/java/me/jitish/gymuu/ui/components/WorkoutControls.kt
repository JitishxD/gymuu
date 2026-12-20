package me.jitish.gymuu.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AddCircleOutline
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.RemoveCircleOutline
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import me.jitish.gymuu.ui.theme.GymuuBorder
import me.jitish.gymuu.ui.theme.GymuuCard
import me.jitish.gymuu.ui.theme.GymuuDanger
import me.jitish.gymuu.ui.theme.GymuuMuted

@Composable
internal fun WorkoutHeader(
    routineTitle: String,
    title: String,
    onMenu: () -> Unit,
    onRename: () -> Unit,
    onAddDay: () -> Unit,
    onRemoveDay: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    modifier: Modifier = Modifier
) {
    FlowRow(
        modifier = modifier.fillMaxWidth(),
        itemVerticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        CompactIconButton(onClick = onMenu) { Icon(Icons.Default.Menu, contentDescription = "Menu", tint = Color.White, modifier = Modifier.size(22.dp)) }
        Row(
            modifier = Modifier
                .weight(1f)
                .widthIn(min = 104.dp)
                .heightIn(min = 48.dp)
                .clip(RoundedCornerShape(5.dp))
                .clickable(onClick = onRename)
                .padding(vertical = 4.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.weight(1f, fill = false)) {
                Text(
                    routineTitle.uppercase(),
                    color = GymuuMuted,
                    fontSize = 10.sp,
                    lineHeight = 14.sp,
                    letterSpacing = 0.4.sp,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(title, color = Color.White, fontSize = 15.sp, lineHeight = 20.sp, letterSpacing = 1.5.sp, textAlign = TextAlign.Center, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Spacer(Modifier.width(4.dp))
            Icon(Icons.Default.Edit, contentDescription = "Rename day", tint = GymuuMuted, modifier = Modifier.size(14.dp))
        }
        Row {
            CompactIconButton(onClick = onAddDay) { Icon(Icons.Default.AddCircleOutline, contentDescription = "Add day", tint = Color.White, modifier = Modifier.size(19.dp)) }
            CompactIconButton(onClick = onRemoveDay) { Icon(Icons.Default.RemoveCircleOutline, contentDescription = "Remove day", tint = GymuuDanger, modifier = Modifier.size(19.dp)) }
            CompactIconButton(onClick = onPrevious) { Icon(Icons.Default.ChevronLeft, contentDescription = "Previous day", tint = Color.White, modifier = Modifier.size(22.dp)) }
            CompactIconButton(onClick = onNext) { Icon(Icons.Default.ChevronRight, contentDescription = "Next day", tint = Color.White, modifier = Modifier.size(22.dp)) }
        }
    }
}

@Composable
internal fun TopTitleBar(title: String, onBack: () -> Unit) {
    Box(modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp), contentAlignment = Alignment.Center) {
        CompactIconButton(onClick = onBack, modifier = Modifier.align(Alignment.CenterStart)) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = Color.White, modifier = Modifier.size(29.dp))
        }
        Text(
            title, modifier = Modifier.padding(horizontal = 48.dp), textAlign = TextAlign.Center,
            color = Color.White, fontSize = 19.sp, letterSpacing = 1.5.sp
        )
    }
}

@Composable
internal fun SearchBox(query: TextFieldState) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 63.dp)
            .clip(RoundedCornerShape(7.dp))
            .background(GymuuCard)
            .border(1.dp, GymuuBorder, RoundedCornerShape(7.dp))
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(13.dp)
    ) {
        Icon(Icons.Default.Search, contentDescription = null, tint = GymuuMuted, modifier = Modifier.size(29.dp))
        BasicTextField(
            state = query,
            lineLimits = TextFieldLineLimits.SingleLine,
            textStyle = TextStyle(color = Color.White, fontSize = 17.sp),
            modifier = Modifier
                .weight(1f)
                .heightIn(min = 48.dp)
                .semantics { contentDescription = "Search exercises" }
                .clearFocusOnKeyboardDismiss(),
            decorator = { inner ->
                Box(contentAlignment = Alignment.CenterStart) {
                    if (query.text.isEmpty()) Text("Search exercise...", color = GymuuMuted, fontSize = 17.sp)
                    inner()
                }
            }
        )
    }
}

@Composable
internal fun CategoryChip(label: String, selected: Boolean, onClick: () -> Unit) {
    Surface(
        selected = selected,
        onClick = onClick,
        modifier = Modifier.heightIn(min = 48.dp),
        shape = CircleShape,
        color = if (selected) Color.White else GymuuCard,
        border = BorderStroke(1.dp, if (selected) Color.White else GymuuBorder)
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 20.dp)) {
            Text(
                text = label,
                color = if (selected) Color.Black else Color.White,
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Clip,
                softWrap = false
            )
        }
    }
}
