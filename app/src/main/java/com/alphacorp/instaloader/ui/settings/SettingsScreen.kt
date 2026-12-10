package com.alphacorp.instaloader.ui.settings

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.alphacorp.instaloader.R
import com.alphacorp.instaloader.ui.components.DeveloperCredits
import com.alphacorp.instaloader.ui.components.DownloadLocationSection
import com.alphacorp.instaloader.ui.components.OptionSwitch
import com.alphacorp.instaloader.ui.components.OptionTextField
import com.alphacorp.instaloader.ui.components.SettingsSectionTitle
import com.alphacorp.instaloader.util.AppLanguage
import com.alphacorp.instaloader.util.StorageAccess

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel,
    onBack: () -> Unit,
) {
    val options by viewModel.options.collectAsStateWithLifecycle()
    val downloadLocation by viewModel.downloadLocation.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var selectedLanguage by remember { mutableStateOf(AppLanguage.current(context)) }
    var languageMenuExpanded by remember { mutableStateOf(false) }
    val folderPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree(),
    ) { uri ->
        uri?.let { treeUri ->
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    treeUri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
                )
            }
            StorageAccess.pathFromTreeUri(treeUri)?.let(viewModel::setCustomFolderPath)
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(stringResource(R.string.app_name))
                        Text(
                            text = stringResource(R.string.settings),
                            style = MaterialTheme.typography.labelMedium,
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.back))
                    }
                },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 20.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            SettingsSectionTitle(stringResource(R.string.section_language))
            Text(
                text = stringResource(R.string.language_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Column {
                OutlinedButton(
                    onClick = { languageMenuExpanded = true },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        if (selectedLanguage == AppLanguage.TURKISH) {
                            stringResource(R.string.language_turkish)
                        } else {
                            stringResource(R.string.language_english)
                        },
                    )
                }
                DropdownMenu(
                    expanded = languageMenuExpanded,
                    onDismissRequest = { languageMenuExpanded = false },
                ) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.language_turkish)) },
                        onClick = {
                            languageMenuExpanded = false
                            if (selectedLanguage != AppLanguage.TURKISH) {
                                AppLanguage.set(context, AppLanguage.TURKISH)
                                AppLanguage.recreateActivity(context)
                            }
                        },
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.language_english)) },
                        onClick = {
                            languageMenuExpanded = false
                            if (selectedLanguage != AppLanguage.ENGLISH) {
                                AppLanguage.set(context, AppLanguage.ENGLISH)
                                AppLanguage.recreateActivity(context)
                            }
                        },
                    )
                }
            }

            SettingsSectionTitle(stringResource(R.string.section_media))
            OptionSwitch(stringResource(R.string.media_photos), stringResource(R.string.media_photos_hint), options.downloadPictures, onCheckedChange = { enabled ->
                viewModel.updateOptions { it.copy(downloadPictures = enabled) }
            })
            OptionSwitch(stringResource(R.string.media_videos), stringResource(R.string.media_videos_hint), options.downloadVideos, onCheckedChange = { enabled ->
                viewModel.updateOptions { it.copy(downloadVideos = enabled) }
            })
            OptionSwitch(stringResource(R.string.media_thumbnails), stringResource(R.string.media_thumbnails_hint), options.downloadVideoThumbnails, onCheckedChange = { enabled ->
                viewModel.updateOptions { it.copy(downloadVideoThumbnails = enabled) }
            })
            OptionTextField(stringResource(R.string.slide_range), stringResource(R.string.slide_range_hint), options.slide, onValueChange = { value ->
                viewModel.updateOptions { it.copy(slide = value) }
            })

            SettingsSectionTitle(stringResource(R.string.section_metadata))
            OptionSwitch(stringResource(R.string.metadata_json), stringResource(R.string.metadata_json_hint), options.saveMetadata, onCheckedChange = { enabled ->
                viewModel.updateOptions { it.copy(saveMetadata = enabled) }
            })
            OptionSwitch(stringResource(R.string.metadata_compress), stringResource(R.string.metadata_compress_hint), options.compressJson, onCheckedChange = { enabled ->
                viewModel.updateOptions { it.copy(compressJson = enabled) }
            })
            OptionSwitch(stringResource(R.string.metadata_captions), stringResource(R.string.metadata_captions_hint), options.saveCaptions, onCheckedChange = { enabled ->
                viewModel.updateOptions { it.copy(saveCaptions = enabled) }
            })
            OptionTextField(stringResource(R.string.caption_pattern), stringResource(R.string.caption_pattern_hint), options.postMetadataTxtPattern, onValueChange = { value ->
                viewModel.updateOptions { it.copy(postMetadataTxtPattern = value) }
            })
            OptionTextField(stringResource(R.string.story_metadata_pattern), stringResource(R.string.story_metadata_pattern_hint), options.storyitemMetadataTxtPattern, onValueChange = { value ->
                viewModel.updateOptions { it.copy(storyitemMetadataTxtPattern = value) }
            })
            OptionSwitch(stringResource(R.string.metadata_geotags), stringResource(R.string.metadata_geotags_hint), options.downloadGeotags, onCheckedChange = { enabled ->
                viewModel.updateOptions { it.copy(downloadGeotags = enabled) }
            })
            OptionSwitch(stringResource(R.string.metadata_comments), stringResource(R.string.metadata_comments_hint), options.downloadComments, onCheckedChange = { enabled ->
                viewModel.updateOptions { it.copy(downloadComments = enabled) }
            })

            SettingsSectionTitle(stringResource(R.string.section_profile_content))
            OptionSwitch(stringResource(R.string.profile_picture), stringResource(R.string.profile_picture_hint), options.profilePic, onCheckedChange = { enabled ->
                viewModel.updateOptions { it.copy(profilePic = enabled) }
            })
            OptionSwitch(stringResource(R.string.profile_posts), stringResource(R.string.profile_posts_hint), options.posts, onCheckedChange = { enabled ->
                viewModel.updateOptions { it.copy(posts = enabled) }
            })
            OptionSwitch(stringResource(R.string.profile_stories), stringResource(R.string.profile_stories_hint), options.stories, onCheckedChange = { enabled ->
                viewModel.updateOptions { it.copy(stories = enabled) }
            })
            OptionSwitch(stringResource(R.string.profile_highlights), stringResource(R.string.profile_highlights_hint), options.highlights, onCheckedChange = { enabled ->
                viewModel.updateOptions { it.copy(highlights = enabled) }
            })
            OptionSwitch(stringResource(R.string.profile_reels), stringResource(R.string.profile_reels_hint), options.reels, onCheckedChange = { enabled ->
                viewModel.updateOptions { it.copy(reels = enabled) }
            })
            OptionSwitch(stringResource(R.string.profile_igtv), stringResource(R.string.profile_igtv_hint), options.igtv, onCheckedChange = { enabled ->
                viewModel.updateOptions { it.copy(igtv = enabled) }
            })
            OptionSwitch(stringResource(R.string.profile_tagged), stringResource(R.string.profile_tagged_hint), options.tagged, onCheckedChange = { enabled ->
                viewModel.updateOptions { it.copy(tagged = enabled) }
            })

            SettingsSectionTitle(stringResource(R.string.section_filters))
            OptionSwitch(stringResource(R.string.filter_fast_update), stringResource(R.string.filter_fast_update_hint), options.fastUpdate, onCheckedChange = { enabled ->
                viewModel.updateOptions { it.copy(fastUpdate = enabled) }
            })
            OptionTextField(stringResource(R.string.filter_max_count), stringResource(R.string.filter_max_count_hint), options.maxCount?.toString().orEmpty(), onValueChange = { value ->
                viewModel.updateOptions { it.copy(maxCount = value.toIntOrNull()) }
            })
            OptionTextField(stringResource(R.string.filter_post), stringResource(R.string.filter_post_hint), options.postFilter, onValueChange = { value ->
                viewModel.updateOptions { it.copy(postFilter = value) }
            })
            OptionTextField(stringResource(R.string.filter_story), stringResource(R.string.filter_story_hint), options.storyitemFilter, onValueChange = { value ->
                viewModel.updateOptions { it.copy(storyitemFilter = value) }
            })

            SettingsSectionTitle(stringResource(R.string.section_storage))
            DownloadLocationSection(
                location = downloadLocation,
                onSelectPreset = viewModel::selectPreset,
                onChooseFolder = { folderPickerLauncher.launch(null) },
                onResetToDefault = viewModel::resetDownloadLocation,
                modifier = Modifier.padding(bottom = 8.dp),
            )

            SettingsSectionTitle(stringResource(R.string.section_paths))
            OptionTextField(stringResource(R.string.path_directory), stringResource(R.string.path_directory_hint), options.dirnamePattern, onValueChange = { value ->
                viewModel.updateOptions { it.copy(dirnamePattern = value) }
            })
            OptionTextField(stringResource(R.string.path_filename), stringResource(R.string.path_filename_hint), options.filenamePattern, onValueChange = { value ->
                viewModel.updateOptions { it.copy(filenamePattern = value) }
            })
            OptionTextField(stringResource(R.string.path_title), stringResource(R.string.path_title_hint), options.titlePattern, onValueChange = { value ->
                viewModel.updateOptions { it.copy(titlePattern = value) }
            })
            OptionSwitch(stringResource(R.string.path_sanitize), stringResource(R.string.path_sanitize_hint), options.sanitizePaths, onCheckedChange = { enabled ->
                viewModel.updateOptions { it.copy(sanitizePaths = enabled) }
            })

            SettingsSectionTitle(stringResource(R.string.section_network))
            OptionSwitch(stringResource(R.string.network_quiet), stringResource(R.string.network_quiet_hint), options.quiet, onCheckedChange = { enabled ->
                viewModel.updateOptions { it.copy(quiet = enabled) }
            })
            OptionTextField(stringResource(R.string.network_user_agent), stringResource(R.string.network_user_agent_hint), options.userAgent, onValueChange = { value ->
                viewModel.updateOptions { it.copy(userAgent = value) }
            })
            OptionTextField(stringResource(R.string.network_retries), stringResource(R.string.network_retries_hint), options.maxConnectionAttempts.toString(), onValueChange = { value ->
                viewModel.updateOptions { it.copy(maxConnectionAttempts = value.toIntOrNull() ?: 3) }
            })
            OptionTextField(stringResource(R.string.network_timeout), stringResource(R.string.network_timeout_hint), options.requestTimeout.toInt().toString(), onValueChange = { value ->
                viewModel.updateOptions { it.copy(requestTimeout = value.toDoubleOrNull() ?: 300.0) }
            })
            OptionSwitch(stringResource(R.string.network_iphone), stringResource(R.string.network_iphone_hint), options.iphoneSupport, onCheckedChange = { enabled ->
                viewModel.updateOptions { it.copy(iphoneSupport = enabled) }
            })
            OptionSwitch(stringResource(R.string.network_resume), stringResource(R.string.network_resume_hint), options.enableResume, onCheckedChange = { enabled ->
                viewModel.updateOptions { it.copy(enableResume = enabled) }
            })
            OptionTextField(stringResource(R.string.network_resume_prefix), stringResource(R.string.network_resume_prefix_hint), options.resumePrefix, onValueChange = { value ->
                viewModel.updateOptions { it.copy(resumePrefix = value) }
            })
            OptionSwitch(stringResource(R.string.network_resume_expiry), stringResource(R.string.network_resume_expiry_hint), options.checkResumeBbd, onCheckedChange = { enabled ->
                viewModel.updateOptions { it.copy(checkResumeBbd = enabled) }
            })

            OutlinedButton(
                onClick = viewModel::resetOptions,
                modifier = Modifier.padding(vertical = 24.dp),
            ) {
                Text(stringResource(R.string.reset_settings))
            }

            DeveloperCredits(
                modifier = Modifier.padding(bottom = 32.dp),
            )
        }
    }
}
