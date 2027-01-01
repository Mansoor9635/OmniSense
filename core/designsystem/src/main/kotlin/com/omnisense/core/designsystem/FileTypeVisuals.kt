package com.omnisense.core.designsystem

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.InsertDriveFile
import androidx.compose.material.icons.automirrored.outlined.TextSnippet
import androidx.compose.material.icons.outlined.Android
import androidx.compose.material.icons.outlined.AudioFile
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.FolderZip
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material.icons.outlined.Screenshot
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.VideoFile
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import com.omnisense.core.domain.ItemKind

@Composable
fun itemKindIcon(kind: ItemKind): ImageVector = when (kind) {
    ItemKind.PDF -> Icons.Outlined.PictureAsPdf
    ItemKind.IMAGE -> Icons.Outlined.Image
    ItemKind.SCREENSHOT -> Icons.Outlined.Screenshot
    ItemKind.VIDEO -> Icons.Outlined.VideoFile
    ItemKind.AUDIO -> Icons.Outlined.AudioFile
    ItemKind.CODE -> Icons.Outlined.Code
    ItemKind.ARCHIVE -> Icons.Outlined.FolderZip
    ItemKind.OFFICE_DOC, ItemKind.TEXT -> Icons.Outlined.Description
    ItemKind.APP -> Icons.Outlined.Android
    ItemKind.SETTING -> Icons.Outlined.Settings
    ItemKind.SNIPPET -> Icons.AutoMirrored.Outlined.TextSnippet
    else -> Icons.AutoMirrored.Outlined.InsertDriveFile
}

@Composable
fun itemKindTint(kind: ItemKind): Color {
    val c = OmniTheme.colors
    return when (kind) {
        ItemKind.PDF -> c.typePdf
        ItemKind.IMAGE, ItemKind.SCREENSHOT -> c.typeImage
        ItemKind.VIDEO -> c.typeVideo
        ItemKind.AUDIO -> c.typeAudio
        ItemKind.CODE -> c.typeCode
        ItemKind.ARCHIVE -> c.typeArchive
        ItemKind.OFFICE_DOC, ItemKind.TEXT -> c.typeDoc
        ItemKind.APP -> c.typeApp
        ItemKind.SETTING -> c.typeSetting
        else -> c.textTertiary
    }
}

fun itemKindBadge(kind: ItemKind, extension: String? = null): String = when (kind) {
    ItemKind.PDF -> "PDF"
    ItemKind.IMAGE -> "Photo"
    ItemKind.SCREENSHOT -> "Screenshot"
    ItemKind.VIDEO -> "Video"
    ItemKind.AUDIO -> "Audio"
    ItemKind.CODE -> extension?.uppercase()?.take(4) ?: "Code"
    ItemKind.ARCHIVE -> extension?.uppercase()?.take(3) ?: "ZIP"
    ItemKind.OFFICE_DOC -> extension?.uppercase()?.take(4) ?: "Doc"
    ItemKind.TEXT -> extension?.uppercase()?.take(3) ?: "Text"
    ItemKind.APP -> "App"
    ItemKind.SETTING -> "Setting"
    ItemKind.SNIPPET -> "Note"
    else -> extension?.uppercase()?.take(4) ?: "File"
}
