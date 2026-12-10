package com.alphacorp.instaloader.ui.settings

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.alphacorp.instaloader.R
import com.alphacorp.instaloader.ui.components.DeveloperCredits
import com.alphacorp.instaloader.ui.components.DownloadLocationSection
import com.alphacorp.instaloader.ui.components.OptionSwitch
import com.alphacorp.instaloader.ui.components.OptionTextField
import com.alphacorp.instaloader.ui.components.SettingsSectionTitle
import com.alphacorp.instaloader.util.AppLanguage
import com.alphacorp.instaloader.util.StorageAccess
import kotlinx.coroutines.launch

private data class SettingsPage(val title: Int, val icon: ImageVector)

private val settingsPages = listOf(
    SettingsPage(R.string.section_language, Icons.Default.Language),
    SettingsPage(R.string.section_media, Icons.Default.Image),
    SettingsPage(R.string.section_metadata, Icons.Default.Info),
    SettingsPage(R.string.section_profile_content, Icons.Default.Person),
    SettingsPage(R.string.section_filters, Icons.Default.FilterList),
    SettingsPage(R.string.section_storage, Icons.Default.Storage),
    SettingsPage(R.string.section_paths, Icons.Default.Folder),
    SettingsPage(R.string.section_network, Icons.Default.Wifi),
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(viewModel: SettingsViewModel, onBack: () -> Unit) {
    val options by viewModel.options.collectAsStateWithLifecycle()
    val downloadLocation by viewModel.downloadLocation.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val selectedLanguage = remember { mutableStateOf(AppLanguage.current(context)) }
    var languageMenuExpanded by remember { mutableStateOf(false) }
    val pagerState = rememberPagerState(pageCount = { settingsPages.size })
    val scope = rememberCoroutineScope()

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
                        Text(stringResource(R.string.settings), style = MaterialTheme.typography.labelMedium)
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.back),
                        )
                    }
                },
            )
        },
        bottomBar = {
            SettingsBottomBar(
                selectedPage = pagerState.currentPage,
                onSelect = { page -> scope.launch { pagerState.animateScrollToPage(page) } },
            )
        },
    ) { padding ->
        HorizontalPager(state = pagerState, modifier = Modifier.fillMaxSize().padding(padding)) { page ->
            Column(
                modifier = Modifier.fillMaxSize().padding(horizontal = 20.dp, vertical = 12.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                when (page) {
                    0 -> {
                        SettingsSectionTitle(stringResource(R.string.section_language))
                        Text(stringResource(R.string.language_hint), style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                        OutlinedButton(onClick = { languageMenuExpanded = true }, modifier = Modifier.fillMaxWidth()) {
                            Text(
                                if (selectedLanguage.value == AppLanguage.TURKISH) stringResource(R.string.language_turkish)
                                else stringResource(R.string.language_english),
                            )
                        }
                        DropdownMenu(expanded = languageMenuExpanded, onDismissRequest = { languageMenuExpanded = false }) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.language_turkish)) },
                                onClick = {
                                    languageMenuExpanded = false
                                    if (selectedLanguage.value != AppLanguage.TURKISH) {
                                        AppLanguage.set(context, AppLanguage.TURKISH)
                                        AppLanguage.recreateActivity(context)
                                    }
                                },
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.language_english)) },
                                onClick = {
                                    languageMenuExpanded = false
                                    if (selectedLanguage.value != AppLanguage.ENGLISH) {
                                        AppLanguage.set(context, AppLanguage.ENGLISH)
                                        AppLanguage.recreateActivity(context)
                                    }
                                },
                            )
                        }
                    }
                    1 -> {
                        SettingsSectionTitle(stringResource(R.string.section_media))
                        OptionSwitch(stringResource(R.string.media_photos), stringResource(R.string.media_photos_hint), options.downloadPictures, onCheckedChange = { value ->
                            viewModel.updateOptions { it.copy(downloadPictures = value) }
                        })
                        OptionSwitch(stringResource(R.string.media_videos), stringResource(R.string.media_videos_hint), options.downloadVideos, onCheckedChange = { value ->
                            viewModel.updateOptions { it.copy(downloadVideos = value) }
                        })
                        OptionSwitch(stringResource(R.string.media_thumbnails), stringResource(R.string.media_thumbnails_hint), options.downloadVideoThumbnails, onCheckedChange = { value ->
                            viewModel.updateOptions { it.copy(downloadVideoThumbnails = value) }
                        })
                        OptionTextField(stringResource(R.string.slide_range), stringResource(R.string.slide_range_hint), options.slide, onValueChange = { value ->
                            viewModel.updateOptions { it.copy(slide = value) }
                        })
                    }
                    2 -> {
                        SettingsSectionTitle(stringResource(R.string.section_metadata))
                        OptionSwitch(stringResource(R.string.metadata_json), stringResource(R.string.metadata_json_hint), options.saveMetadata, onCheckedChange = { value ->
                            viewModel.updateOptions { it.copy(saveMetadata = value) }
                        })
                        OptionSwitch(stringResource(R.string.metadata_compress), stringResource(R.string.metadata_compress_hint), options.compressJson, onCheckedChange = { value ->
                            viewModel.updateOptions { it.copy(compressJson = value) }
                        })
                        OptionSwitch(stringResource(R.string.metadata_captions), stringResource(R.string.metadata_captions_hint), options.saveCaptions, onCheckedChange = { value ->
                            viewModel.updateOptions { it.copy(saveCaptions = value) }
                        })
                        OptionTextField(stringResource(R.string.caption_pattern), stringResource(R.string.caption_pattern_hint), options.postMetadataTxtPattern, onValueChange = { value ->
                            viewModel.updateOptions { it.copy(postMetadataTxtPattern = value) }
                        })
                        OptionTextField(stringResource(R.string.story_metadata_pattern), stringResource(R.string.story_metadata_pattern_hint), options.storyitemMetadataTxtPattern, onValueChange = { value ->
                            viewModel.updateOptions { it.copy(storyitemMetadataTxtPattern = value) }
                        })
                        OptionSwitch(stringResource(R.string.metadata_geotags), stringResource(R.string.metadata_geotags_hint), options.downloadGeotags, onCheckedChange = { value ->
                            viewModel.updateOptions { it.copy(downloadGeotags = value) }
                        })
                        OptionSwitch(stringResource(R.string.metadata_comments), stringResource(R.string.metadata_comments_hint), options.downloadComments, onCheckedChange = { value ->
                            viewModel.updateOptions { it.copy(downloadComments = value) }
                        })
                    }
                    3 -> {
                        SettingsSectionTitle(stringResource(R.string.section_profile_content))
                        OptionSwitch(stringResource(R.string.profile_picture), stringResource(R.string.profile_picture_hint), options.profilePic, onCheckedChange = { value ->
                            viewModel.updateOptions { it.copy(profilePic = value) }
                        })
                        OptionSwitch(stringResource(R.string.profile_posts), stringResource(R.string.profile_posts_hint), options.posts, onCheckedChange = { value ->
                            viewModel.updateOptions { it.copy(posts = value) }
                        })
                        OptionSwitch(stringResource(R.string.profile_stories), stringResource(R.string.profile_stories_hint), options.stories, onCheckedChange = { value ->
                            viewModel.updateOptions { it.copy(stories = value) }
                        })
                        OptionSwitch(stringResource(R.string.profile_highlights), stringResource(R.string.profile_highlights_hint), options.highlights, onCheckedChange = { value ->
                            viewModel.updateOptions { it.copy(highlights = value) }
                        })
                        OptionSwitch(stringResource(R.string.profile_reels), stringResource(R.string.profile_reels_hint), options.reels, onCheckedChange = { value ->
                            viewModel.updateOptions { it.copy(reels = value) }
                        })
                        OptionSwitch(stringResource(R.string.profile_igtv), stringResource(R.string.profile_igtv_hint), options.igtv, onCheckedChange = { value ->
                            viewModel.updateOptions { it.copy(igtv = value) }
                        })
                        OptionSwitch(stringResource(R.string.profile_tagged), stringResource(R.string.profile_tagged_hint), options.tagged, onCheckedChange = { value ->
                            viewModel.updateOptions { it.copy(tagged = value) }
                        })
                    }
                    4 -> {
                        SettingsSectionTitle(stringResource(R.string.section_filters))
                        OptionSwitch(stringResource(R.string.filter_fast_update), stringResource(R.string.filter_fast_update_hint), options.fastUpdate, onCheckedChange = { value ->
                            viewModel.updateOptions { it.copy(fastUpdate = value) }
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
                    }
                    5 -> {
                        SettingsSectionTitle(stringResource(R.string.section_storage))
                        DownloadLocationSection(
                            location = downloadLocation,
                            onSelectPreset = viewModel::selectPreset,
                            onChooseFolder = { folderPickerLauncher.launch(null) },
                            onResetToDefault = viewModel::resetDownloadLocation,
                            modifier = Modifier.padding(bottom = 8.dp),
                        )
                    }
                    6 -> {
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
                        OptionSwitch(stringResource(R.string.path_sanitize), stringResource(R.string.path_sanitize_hint), options.sanitizePaths, onCheckedChange = { value ->
                            viewModel.updateOptions { it.copy(sanitizePaths = value) }
                        })
                    }
                    7 -> {
                        SettingsSectionTitle(stringResource(R.string.section_network))
                        OptionSwitch(stringResource(R.string.network_quiet), stringResource(R.string.network_quiet_hint), options.quiet, onCheckedChange = { value ->
                            viewModel.updateOptions { it.copy(quiet = value) }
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
                        OptionSwitch(stringResource(R.string.network_iphone), stringResource(R.string.network_iphone_hint), options.iphoneSupport, onCheckedChange = { value ->
                            viewModel.updateOptions { it.copy(iphoneSupport = value) }
                        })
                        OptionSwitch(stringResource(R.string.network_resume), stringResource(R.string.network_resume_hint), options.enableResume, onCheckedChange = { value ->
                            viewModel.updateOptions { it.copy(enableResume = value) }
                        })
                        OptionTextField(stringResource(R.string.network_resume_prefix), stringResource(R.string.network_resume_prefix_hint), options.resumePrefix, onValueChange = { value ->
                            viewModel.updateOptions { it.copy(resumePrefix = value) }
                        })
                        OptionSwitch(stringResource(R.string.network_resume_expiry), stringResource(R.string.network_resume_expiry_hint), options.checkResumeBbd, onCheckedChange = { value ->
                            viewModel.updateOptions { it.copy(checkResumeBbd = value) }
                        })
                        OutlinedButton(onClick = viewModel::resetOptions, modifier = Modifier.padding(vertical = 24.dp)) {
                            Text(stringResource(R.string.reset_settings))
                        }
                        DeveloperCredits(modifier = Modifier.padding(bottom = 24.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsBottomBar(selectedPage: Int, onSelect: (Int) -> Unit) {
    Surface(color = MaterialTheme.colorScheme.surface, tonalElevation = 0.dp) {
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 8.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            settingsPages.forEachIndexed { index, page ->
                val selected = selectedPage == index
                Column(
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (selected) MaterialTheme.colorScheme.surfaceContainerHigh else MaterialTheme.colorScheme.surface)
                        .clickable { onSelect(index) }
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    Icon(
                        imageVector = page.icon,
                        contentDescription = stringResource(page.title),
                        tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = stringResource(page.title),
                        color = if (selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 10.sp,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}
