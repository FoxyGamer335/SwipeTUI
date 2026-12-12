package com.example.tuilauncher.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.example.tuilauncher.data.AppItemSize
import com.example.tuilauncher.ui.theme.TuiColors

data class TuiGridMetrics(
    val columns: Int,
    val tileHeight: Dp,
    val iconSp: TextUnit,
    val textSp: TextUnit
)

fun tuiGridMetricsFor(itemSize: AppItemSize): TuiGridMetrics = when (itemSize) {
    AppItemSize.SMALL -> TuiGridMetrics(columns = 4, tileHeight = 76.dp, iconSp = 20.sp, textSp = 10.sp)
    AppItemSize.MEDIUM -> TuiGridMetrics(columns = 3, tileHeight = 90.dp, iconSp = 26.sp, textSp = 11.sp)
    AppItemSize.LARGE -> TuiGridMetrics(columns = 2, tileHeight = 108.dp, iconSp = 32.sp, textSp = 13.sp)
}

@Composable
fun TuiDialog(
    title: String,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    Dialog(onDismissRequest = onDismiss) {
        Column(
            modifier = modifier
                .fillMaxWidth()
                .background(TuiColors.Background)
                .border(1.dp, TuiColors.Accent)
                .padding(14.dp)
        ) {
            Text(
                text = title,
                color = TuiColors.Accent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(10.dp))
            content()
        }
    }
}

@Composable
fun TuiConfirmRow(
    confirmText: String = "[ ОК ]",
    cancelText: String = "[ ОТМЕНА ]",
    onCancel: () -> Unit,
    onConfirm: () -> Unit
) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
        Text(
            text = cancelText,
            color = TuiColors.TextMuted,
            modifier = Modifier
                .clickable(onClick = onCancel)
                .padding(8.dp)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = confirmText,
            color = TuiColors.Accent,
            modifier = Modifier
                .clickable(onClick = onConfirm)
                .padding(8.dp)
        )
    }
}

@Composable
fun TuiConfirmDialog(
    title: String,
    message: String,
    confirmText: String = "[ УДАЛИТЬ ]",
    cancelText: String = "[ ОТМЕНА ]",
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    TuiDialog(title = title, onDismiss = onDismiss) {
        Text(text = message, color = TuiColors.TextPrimary)
        Spacer(modifier = Modifier.height(14.dp))
        TuiConfirmRow(
            confirmText = confirmText,
            cancelText = cancelText,
            onCancel = onDismiss,
            onConfirm = onConfirm
        )
    }
}

@Composable
fun TuiMenuOption(
    text: String,
    color: Color = TuiColors.TextPrimary,
    onClick: () -> Unit
) {
    Text(
        text = text,
        color = color,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp)
    )
}

@Composable
fun TuiBottomActionBar(
    title: String,
    confirmText: String = "[ ПОДТВЕРДИТЬ ]",
    cancelText: String = "[ ОТМЕНА ]",
    onCancel: () -> Unit,
    onConfirm: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(TuiColors.Surface)
            .border(1.dp, TuiColors.Accent)
            .padding(8.dp)
    ) {
        Text(
            text = title,
            color = TuiColors.TextAccent,
            fontSize = 12.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(modifier = Modifier.height(6.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = cancelText,
                color = TuiColors.TextMuted,
                modifier = Modifier
                    .clickable(onClick = onCancel)
                    .padding(6.dp)
            )
            Text(
                text = confirmText,
                color = TuiColors.Accent,
                modifier = Modifier
                    .clickable(onClick = onConfirm)
                    .padding(6.dp)
            )
        }
    }
}

@Composable
fun TuiActionTile(
    text: String,
    active: Boolean = false,
    color: Color = if (active) TuiColors.TextAccent else TuiColors.TextPrimary,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(TuiColors.Surface)
            .border(1.dp, if (active) TuiColors.Accent else TuiColors.Border)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
    ) {
        Text(text = text, color = color)
    }
}