package id.o11.companion.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.o11.companion.ui.theme.O11
import id.o11.companion.ui.theme.O11Type

enum class Tab(val label: String, val icon: ImageVector) {
    BERANDA("Beranda", O11Icons.Home),
    KESEHATAN("Kesehatan", O11Icons.Heart),
    PERANGKAT("Perangkat", O11Icons.Watch),
    PENGATURAN("Pengaturan", O11Icons.Sliders),
}

private val ToggleShape = RoundedCornerShape(13.dp)
private val PillShape = RoundedCornerShape(13.dp)
private val ActionShape = RoundedCornerShape(8.dp)
private val NavItemShape = RoundedCornerShape(16.dp)
private val NavPillShape = RoundedCornerShape(15.dp)

@Composable
fun O11Card(
    modifier: Modifier = Modifier,
    radius: Dp = 24.dp,
    color: Color = O11.Surface,
    bordered: Boolean = true,
    content: @Composable () -> Unit,
) {
    val shape = remember(radius) { RoundedCornerShape(radius) }
    Box(
        modifier = modifier
            .clip(shape)
            .background(color)
            .then(if (bordered) Modifier.border(1.dp, O11.Border, shape) else Modifier)
    ) { content() }
}

@Composable
fun O11Button(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    primary: Boolean = true,
    height: Dp = 48.dp,
    fontSize: TextUnit = 13.5.sp,
) {
    val shape = remember(height) { RoundedCornerShape(height / 2) }
    Box(
        modifier = modifier
            .height(height)
            .clip(shape)
            .background(if (primary) O11.Accent else O11.Surface)
            .then(if (primary) Modifier else Modifier.border(1.dp, O11.Border, shape))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            color = if (primary) O11.Surface else O11.Ink,
            fontSize = fontSize,
            fontWeight = FontWeight.SemiBold,
            lineHeight = (fontSize.value * 1.3).sp,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
fun Toggle(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    Box(
        modifier = modifier
            .size(44.dp, 26.dp)
            .clip(ToggleShape)
            .background(
                when {
                    !enabled -> O11.TrackOff.copy(alpha = 0.6f)
                    checked -> O11.Accent
                    else -> O11.TrackOff
                }
            )
            .clickable(enabled = enabled) { onCheckedChange(!checked) }
            .padding(start = if (checked) 21.dp else 3.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        Box(
            modifier = Modifier
                .size(20.dp)
                .clip(CircleShape)
                .background(if (enabled) O11.Surface else O11.Surface.copy(alpha = 0.7f))
        )
    }
}

@Composable
fun StatusPill(
    text: String,
    bg: Color,
    fg: Color,
    modifier: Modifier = Modifier,
    dot: Color? = null,
    horizontalPadding: Dp = 12.dp,
) {
    Row(
        modifier = modifier
            .height(26.dp)
            .clip(PillShape)
            .background(bg)
            .padding(horizontal = horizontalPadding),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (dot != null) {
            Box(Modifier.size(7.dp).clip(CircleShape).background(dot))
            Spacer(Modifier.width(6.dp))
        }
        Text(text = text, color = fg, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, lineHeight = 16.sp)
    }
}

@Composable
fun IconChip(
    icon: ImageVector,
    tint: Color,
    bg: Color,
    modifier: Modifier = Modifier,
    size: Dp = 36.dp,
    iconSize: Dp = 18.dp,
    radius: Dp = 12.dp,
) {
    val shape = remember(radius) { RoundedCornerShape(radius) }
    Box(
        modifier = modifier
            .size(size)
            .clip(shape)
            .background(bg),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(iconSize))
    }
}

@Composable
fun SectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    action: String? = null,
    onAction: (() -> Unit)? = null,
) {
    Row(
        modifier = modifier.fillMaxWidth().padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text = title, style = O11Type.Section, color = O11.Ink, modifier = Modifier.weight(1f))
        if (action != null) {
            Text(
                text = action,
                style = O11Type.Sub.copy(fontWeight = FontWeight.SemiBold),
                color = O11.Accent,
                modifier = Modifier
                    .clip(ActionShape)
                    .clickable(enabled = onAction != null) { onAction?.invoke() }
                    .padding(horizontal = 4.dp, vertical = 2.dp),
            )
        }
    }
}

@Composable
fun ToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    Row(
        modifier = modifier.fillMaxWidth().padding(vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(
                text = title,
                fontSize = 13.5.sp,
                fontWeight = FontWeight.SemiBold,
                lineHeight = 18.sp,
                color = if (enabled) O11.Ink else O11.Faint,
            )
            Spacer(Modifier.height(2.dp))
            Text(text = subtitle, style = O11Type.Tiny, color = O11.Muted)
        }
        Toggle(checked = checked, onCheckedChange = onCheckedChange, enabled = enabled)
    }
}

@Composable
fun BottomNav(
    selected: Tab,
    onSelect: (Tab) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(O11.Surface)
            .navigationBarsPadding(),
    ) {
        Box(Modifier.fillMaxWidth().height(1.dp).background(O11.Border))
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 8.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
        ) {
            Tab.entries.forEach { tab ->
                val active = tab == selected
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clip(NavItemShape)
                        .clickable { onSelect(tab) }
                        .padding(vertical = 2.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(
                        modifier = Modifier
                            .width(48.dp)
                            .height(28.dp)
                            .clip(NavPillShape)
                            .background(if (active) O11.Mint else Color.Transparent),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = tab.icon,
                            contentDescription = tab.label,
                            tint = if (active) O11.Accent else O11.Muted,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = tab.label,
                        fontSize = 11.sp,
                        lineHeight = 14.sp,
                        fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                        color = if (active) O11.Accent else O11.Muted,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        softWrap = false,
                    )
                }
            }
        }
    }
}
