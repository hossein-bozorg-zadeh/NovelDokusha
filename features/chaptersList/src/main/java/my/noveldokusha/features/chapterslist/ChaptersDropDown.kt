package my.noveldokusha.features.chapterslist

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.Extension
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import my.noveldokusha.chapterslist.R

@Composable
internal fun ChaptersDropDown(
    isLocalSource: Boolean,
    openInBrowser: () -> Unit,
    onSearchBookInDatabase: () -> Unit,
    onFindOtherSource: () -> Unit,
    onResumeReading: () -> Unit,
    onChangeCover: () -> Unit,
) {
    if (!isLocalSource) DropdownMenuItem(
        onClick = openInBrowser,
        text = {
            Text(text = stringResource(id = R.string.open_in_browser))
        },
        leadingIcon = {
            Icon(Icons.Outlined.Public, stringResource(R.string.open_in_browser))
        }
    )
    DropdownMenuItem(
        onClick = onSearchBookInDatabase,
        text = {
            Text(text = stringResource(R.string.find_in_database))
        },
        leadingIcon = {
            Icon(
                Icons.Outlined.Search,
                stringResource(R.string.find_in_database)
            )
        }
    )
    if (!isLocalSource) DropdownMenuItem(
        onClick = onFindOtherSource,
        text = {
            Text(text = stringResource(R.string.chapters_find_other_source_short))
        },
        leadingIcon = {
            Icon(
                Icons.Outlined.Extension,
                stringResource(R.string.chapters_find_other_source_short),
            )
        }
    )
    DropdownMenuItem(
        onClick = onResumeReading,
        text = {
            Text(text = stringResource(id = R.string.resume_reading))
        },
        leadingIcon = {
            Icon(
                Icons.Filled.PlayArrow,
                stringResource(R.string.resume_reading),
            )
        }
    )
    DropdownMenuItem(
        onClick = onChangeCover,
        text = {
            Text(text = stringResource(R.string.change_cover))
        },
        leadingIcon = {
            Icon(
                Icons.Filled.Image,
                stringResource(R.string.change_cover),
            )
        }
    )
}