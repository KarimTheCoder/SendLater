package com.fortitude.sendlater.presentation.ui.groups

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Diversity3
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Work
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import com.fortitude.sendlater.domain.model.GroupColor
import com.fortitude.sendlater.domain.model.GroupIcon

fun GroupIcon.toVector(): ImageVector = when (this) {
    GroupIcon.FAMILY -> Icons.Filled.Home
    GroupIcon.CLASSMATES -> Icons.Filled.School
    GroupIcon.COLLEAGUES -> Icons.Filled.Work
    GroupIcon.FRIENDS -> Icons.Filled.Diversity3
    GroupIcon.HEART -> Icons.Filled.Favorite
    GroupIcon.STAR -> Icons.Filled.Star
    GroupIcon.GROUPS -> Icons.Filled.Groups
}

data class GroupBadgeColors(
    val container: Color,
    val content: Color,
)

@Composable
fun GroupColor.toBadgeColors(): GroupBadgeColors = when (this) {
    GroupColor.BLUE -> GroupBadgeColors(Color(0xFFD6E4FF), Color(0xFF1A4B9C))
    GroupColor.TEAL -> GroupBadgeColors(Color(0xFFCFF2EE), Color(0xFF0E5E57))
    GroupColor.GREEN -> GroupBadgeColors(Color(0xFFD5F0D8), Color(0xFF1D622A))
    GroupColor.AMBER -> GroupBadgeColors(Color(0xFFFFE8C2), Color(0xFF7B4D00))
    GroupColor.CORAL -> GroupBadgeColors(Color(0xFFFFD9D6), Color(0xFF8C211C))
    GroupColor.PURPLE -> GroupBadgeColors(Color(0xFFEBD9FF), Color(0xFF532488))
}
