package com.fortitude.sendlater.presentation.ui.components

import android.content.res.Configuration
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BusinessCenter
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.fortitude.sendlater.R
import com.fortitude.sendlater.domain.model.Platform
import com.fortitude.sendlater.presentation.ui.theme.AutoTextTheme
import com.fortitude.sendlater.presentation.ui.theme.Dimens
import com.fortitude.sendlater.presentation.ui.theme.MessengerViolet
import com.fortitude.sendlater.presentation.ui.theme.TelegramBlue
import com.fortitude.sendlater.presentation.ui.theme.WhatsAppGreen

fun platformAccent(platform: Platform): Color = when (platform) {
    Platform.WHATSAPP, Platform.WHATSAPP_BUSINESS -> WhatsAppGreen
    Platform.TELEGRAM -> TelegramBlue
    Platform.MESSENGER -> MessengerViolet
}

@Composable
fun PlatformIcon(
    platform: Platform,
    modifier: Modifier = Modifier,
    tint: Color = MaterialTheme.colorScheme.primary,
    contentDescription: String? = null,
) {
    when (platform) {
        Platform.WHATSAPP -> Icon(
            painter = painterResource(R.drawable.ic_whatsapp),
            contentDescription = contentDescription,
            tint = tint,
            modifier = modifier,
        )
        Platform.WHATSAPP_BUSINESS -> Icon(
            imageVector = Icons.Filled.BusinessCenter,
            contentDescription = contentDescription,
            tint = tint,
            modifier = modifier,
        )
        Platform.TELEGRAM -> Icon(
            painter = painterResource(R.drawable.ic_telegram),
            contentDescription = contentDescription,
            tint = tint,
            modifier = modifier,
        )
        Platform.MESSENGER -> Icon(
            painter = painterResource(R.drawable.ic_messenger),
            contentDescription = contentDescription,
            tint = tint,
            modifier = modifier,
        )
    }
}

@Composable
fun PlatformLogo(
    platform: Platform,
    modifier: Modifier = Modifier,
    contentDescription: String? = null,
) {
    val accent = platformAccent(platform)
    Box(
        modifier = modifier
            .size(32.dp)
            .clip(CircleShape)
            .background(accent.copy(alpha = 0.16f)),
        contentAlignment = Alignment.Center,
    ) {
        PlatformIcon(
            platform = platform,
            tint = accent,
            contentDescription = contentDescription,
            modifier = Modifier.size(18.dp),
        )
    }
}

@Composable
fun PlatformBadge(
    platform: Platform,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Dimens.SpaceSm),
    ) {
        PlatformLogo(platform = platform)
        Text(
            text = platformName(platform),
            style = MaterialTheme.typography.labelLarge,
        )
        if (platform == Platform.MESSENGER) {
            Surface(
                color = MaterialTheme.colorScheme.tertiaryContainer,
                shape = RoundedCornerShape(6.dp),
            ) {
                Text(
                    text = stringResource(R.string.badge_beta),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onTertiaryContainer,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                )
            }
        }
    }
}

@Preview(showBackground = true)
@Preview(showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun PlatformBadgePreview() {
    AutoTextTheme(dynamicColor = false) {
        Surface {
            Column(
                modifier = Modifier.padding(Dimens.SpaceMd),
                verticalArrangement = Arrangement.spacedBy(Dimens.SpaceSm),
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(Dimens.SpaceMd)) {
                    PlatformBadge(Platform.WHATSAPP)
                    PlatformBadge(Platform.WHATSAPP_BUSINESS)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(Dimens.SpaceMd)) {
                    PlatformBadge(Platform.TELEGRAM)
                    PlatformBadge(Platform.MESSENGER)
                }
            }
        }
    }
}
