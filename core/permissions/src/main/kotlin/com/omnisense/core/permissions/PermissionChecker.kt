package com.omnisense.core.permissions

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.ContextCompat
import com.omnisense.core.domain.AccessState
import com.omnisense.core.domain.ContentSourceType
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

data class MediaPermissionSnapshot(
    val photos: AccessState,
    val videos: AccessState,
    val audio: AccessState,
    val contacts: AccessState,
    val calendar: AccessState,
    val persistedFolderUris: List<Uri>,
)

@Singleton
class PermissionChecker @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    fun snapshot(): MediaPermissionSnapshot = MediaPermissionSnapshot(
        photos = checkPhotosAccess(),
        videos = checkVideosAccess(),
        audio = checkAudioAccess(),
        contacts = checkRuntime(Manifest.permission.READ_CONTACTS),
        calendar = checkRuntime(Manifest.permission.READ_CALENDAR),
        persistedFolderUris = context.contentResolver.persistedUriPermissions
            .filter { it.isReadPermission }
            .map { it.uri },
    )

    fun checkAccess(type: ContentSourceType): AccessState = when (type) {
        ContentSourceType.PHOTOS -> checkPhotosAccess()
        ContentSourceType.VIDEOS -> checkVideosAccess()
        ContentSourceType.AUDIO -> checkAudioAccess()
        ContentSourceType.CONTACTS -> checkRuntime(Manifest.permission.READ_CONTACTS)
        ContentSourceType.CALENDAR -> checkRuntime(Manifest.permission.READ_CALENDAR)
        ContentSourceType.APPS, ContentSourceType.SETTINGS, ContentSourceType.SNIPPETS -> AccessState.GRANTED
        ContentSourceType.DOCUMENT_FOLDER, ContentSourceType.DOWNLOADS, ContentSourceType.ARCHIVES -> {
            if (context.contentResolver.persistedUriPermissions.any { it.isReadPermission }) {
                AccessState.GRANTED
            } else {
                AccessState.DENIED
            }
        }
    }

    fun checkPhotosAccess(): AccessState {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            when {
                isGranted(Manifest.permission.READ_MEDIA_IMAGES) -> AccessState.GRANTED
                isGranted(Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED) -> AccessState.PARTIAL
                else -> AccessState.DENIED
            }
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (isGranted(Manifest.permission.READ_MEDIA_IMAGES)) AccessState.GRANTED else AccessState.DENIED
        } else {
            if (isGranted(Manifest.permission.READ_EXTERNAL_STORAGE)) AccessState.GRANTED else AccessState.DENIED
        }
    }

    fun checkVideosAccess(): AccessState {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            when {
                isGranted(Manifest.permission.READ_MEDIA_VIDEO) -> AccessState.GRANTED
                isGranted(Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED) -> AccessState.PARTIAL
                else -> AccessState.DENIED
            }
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (isGranted(Manifest.permission.READ_MEDIA_VIDEO)) AccessState.GRANTED else AccessState.DENIED
        } else {
            if (isGranted(Manifest.permission.READ_EXTERNAL_STORAGE)) AccessState.GRANTED else AccessState.DENIED
        }
    }

    fun checkAudioAccess(): AccessState {
        val perm = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            Manifest.permission.READ_MEDIA_AUDIO
        } else {
            Manifest.permission.READ_EXTERNAL_STORAGE
        }
        return if (isGranted(perm)) AccessState.GRANTED else AccessState.DENIED
    }

    fun photosRequestPermissions(): Array<String> = when {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE -> arrayOf(
            Manifest.permission.READ_MEDIA_IMAGES,
            Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED,
        )
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU -> arrayOf(Manifest.permission.READ_MEDIA_IMAGES)
        else -> arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
    }

    fun videosRequestPermissions(): Array<String> = when {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE -> arrayOf(
            Manifest.permission.READ_MEDIA_VIDEO,
            Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED,
        )
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU -> arrayOf(Manifest.permission.READ_MEDIA_VIDEO)
        else -> arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
    }

    fun audioRequestPermissions(): Array<String> = when {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU -> arrayOf(Manifest.permission.READ_MEDIA_AUDIO)
        else -> arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
    }

    fun appSettingsIntent(): Intent = Intent(
        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
        Uri.fromParts("package", context.packageName, null),
    ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    private fun checkRuntime(permission: String): AccessState =
        if (isGranted(permission)) AccessState.GRANTED else AccessState.DENIED

    private fun isGranted(permission: String): Boolean =
        ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED
}
