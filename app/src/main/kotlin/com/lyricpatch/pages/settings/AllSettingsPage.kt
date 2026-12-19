package com.lyricpatch.pages.settings

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.lyricpatch.lib.SettingsSectionsLayout
import com.lyricpatch.ui.ConfigSession

@Composable
internal fun AllSettingsPage(
    session: ConfigSession,
    actions: SettingsPageActions,
    contentModifier: Modifier,
) {
    SettingsSectionsLayout(
        sections = lyricsSettingsSections(session) +
            displaySettingsSections(session, actions.pickFont) +
            animationSettingsSections() +
            appFilterSettingsSections(session) +
            moduleSettingsSections(session, actions),
        modifier = contentModifier,
        contentPadding = PaddingValues(top = 6.dp, bottom = 28.dp),
    )
}
