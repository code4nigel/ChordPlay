package com.music.bitchord.ui.screens.settings.sections

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Podcasts
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.bitchord.R
import com.music.bitchord.data.settings.AppSettings
import com.music.bitchord.data.sponsorblock.SponsorBlock
import com.music.bitchord.ui.components.IosSwitch
import com.music.bitchord.ui.screens.RowDivider
import com.music.bitchord.ui.screens.SegmentedControl
import com.music.bitchord.ui.screens.SettingsGroup
import com.music.bitchord.ui.screens.SettingsRow
import com.music.bitchord.ui.screens.SettingsSectionDivider
import com.music.bitchord.ui.screens.SettingsSubPageHeader

/**
 * Dedicated SponsorBlock settings page under Settings -> Your Preferences -> SponsorBlock.
 */
@Composable
fun SponsorBlockSection(
    onBack: () -> Unit,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
) {
    val enabled by AppSettings.sponsorBlockEnabled.collectAsStateWithLifecycle()
    val skipMode by AppSettings.sponsorBlockSkipMode.collectAsStateWithLifecycle()
    val categories by AppSettings.sponsorBlockCategories.collectAsStateWithLifecycle()
    val podcasts by AppSettings.sponsorBlockPodcasts.collectAsStateWithLifecycle()
    val showToast by AppSettings.sponsorBlockToast.collectAsStateWithLifecycle()
    val scrollState = rememberScrollState()
    val context = LocalContext.current

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(scrollState)
            .padding(contentPadding),
    ) {
        SettingsSubPageHeader(
            title = stringResource(R.string.sponsorblock_title),
            onBack = onBack,
            scrollState = scrollState,
        )

        SettingsGroup(header = null, topSpacing = 14.dp) {
            SettingsRow(
                icon = Icons.Rounded.FastForward,
                title = stringResource(R.string.sponsorblock_enable),
                subtitle = stringResource(R.string.sponsorblock_enable_subtitle),
                trailing = {
                    IosSwitch(
                        checked = enabled,
                        onCheckedChange = AppSettings::setSponsorBlockEnabled,
                    )
                },
                onClick = { AppSettings.setSponsorBlockEnabled(!enabled) },
            )

            AnimatedVisibility(visible = enabled) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    RowDivider()

                    SettingsRow(
                        icon = Icons.Rounded.Tune,
                        title = stringResource(R.string.sponsorblock_skip_mode),
                        subtitle = stringResource(
                            if (skipMode == SponsorBlock.SkipMode.AUTO_SKIP) {
                                R.string.sponsorblock_mode_auto_subtitle
                            } else {
                                R.string.sponsorblock_mode_manual_subtitle
                            },
                        ),
                    )
                    SegmentedControl(
                        options = listOf(
                            stringResource(R.string.sponsorblock_mode_auto),
                            stringResource(R.string.sponsorblock_mode_manual),
                        ),
                        selectedIndex = if (skipMode == SponsorBlock.SkipMode.AUTO_SKIP) 0 else 1,
                        onSelect = { idx ->
                            AppSettings.setSponsorBlockSkipMode(
                                if (idx == 0) SponsorBlock.SkipMode.AUTO_SKIP else SponsorBlock.SkipMode.MANUAL_SKIP,
                            )
                        },
                        modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 14.dp),
                    )

                    SettingsSectionDivider(title = stringResource(R.string.sponsorblock_categories))

                    SponsorBlock.Category.entries.forEachIndexed { index, category ->
                        if (index > 0) RowDivider()
                        val checked = category.key in categories
                        SettingsRow(
                            title = stringResource(category.titleRes()),
                            subtitle = stringResource(category.subtitleRes()),
                            trailing = {
                                IosSwitch(
                                    checked = checked,
                                    onCheckedChange = { AppSettings.setSponsorBlockCategory(category.key, it) },
                                )
                            },
                            onClick = { AppSettings.setSponsorBlockCategory(category.key, !checked) },
                        )
                    }

                    SettingsSectionDivider(title = stringResource(R.string.sponsorblock_behavior))

                    SettingsRow(
                        icon = Icons.Rounded.Podcasts,
                        title = stringResource(R.string.sponsorblock_podcasts),
                        subtitle = stringResource(R.string.sponsorblock_podcasts_subtitle),
                        trailing = {
                            IosSwitch(
                                checked = podcasts,
                                onCheckedChange = AppSettings::setSponsorBlockPodcasts,
                            )
                        },
                        onClick = { AppSettings.setSponsorBlockPodcasts(!podcasts) },
                    )
                    RowDivider()
                    SettingsRow(
                        icon = Icons.Rounded.NotificationsActive,
                        title = stringResource(R.string.sponsorblock_toast),
                        subtitle = stringResource(R.string.sponsorblock_toast_subtitle),
                        trailing = {
                            IosSwitch(
                                checked = showToast,
                                onCheckedChange = AppSettings::setSponsorBlockToast,
                            )
                        },
                        onClick = { AppSettings.setSponsorBlockToast(!showToast) },
                    )
                }
            }
        }

        Spacer(Modifier.height(14.dp))
        Text(
            text = stringResource(R.string.sponsorblock_attribution),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 24.dp),
        )
        Text(
            text = SponsorBlock.SITE,
            style = MaterialTheme.typography.bodySmall.copy(textDecoration = TextDecoration.Underline),
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier
                .padding(horizontal = 24.dp, vertical = 4.dp)
                .clickable {
                    runCatching {
                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(SponsorBlock.SITE)))
                    }
                },
        )
        Spacer(Modifier.height(24.dp))
    }
}

fun SponsorBlock.Category.titleRes(): Int = when (this) {
    SponsorBlock.Category.MUSIC_OFFTOPIC -> R.string.sponsorblock_cat_music_offtopic
    SponsorBlock.Category.SPONSOR -> R.string.sponsorblock_cat_sponsor
    SponsorBlock.Category.SELFPROMO -> R.string.sponsorblock_cat_selfpromo
    SponsorBlock.Category.INTERACTION -> R.string.sponsorblock_cat_interaction
    SponsorBlock.Category.INTRO -> R.string.sponsorblock_cat_intro
    SponsorBlock.Category.OUTRO -> R.string.sponsorblock_cat_outro
    SponsorBlock.Category.PREVIEW -> R.string.sponsorblock_cat_preview
    SponsorBlock.Category.FILLER -> R.string.sponsorblock_cat_filler
}

private fun SponsorBlock.Category.subtitleRes(): Int = when (this) {
    SponsorBlock.Category.MUSIC_OFFTOPIC -> R.string.sponsorblock_cat_music_offtopic_desc
    SponsorBlock.Category.SPONSOR -> R.string.sponsorblock_cat_sponsor_desc
    SponsorBlock.Category.SELFPROMO -> R.string.sponsorblock_cat_selfpromo_desc
    SponsorBlock.Category.INTERACTION -> R.string.sponsorblock_cat_interaction_desc
    SponsorBlock.Category.INTRO -> R.string.sponsorblock_cat_intro_desc
    SponsorBlock.Category.OUTRO -> R.string.sponsorblock_cat_outro_desc
    SponsorBlock.Category.PREVIEW -> R.string.sponsorblock_cat_preview_desc
    SponsorBlock.Category.FILLER -> R.string.sponsorblock_cat_filler_desc
}
