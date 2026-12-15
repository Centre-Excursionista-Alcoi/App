package org.centrexcursionistalcoi.app.ui.reusable

import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import cea_app.composeapp.generated.resources.Res
import cea_app.composeapp.generated.resources.close
import cea_app.composeapp.generated.resources.create
import cea_app.composeapp.generated.resources.delete
import cea_app.composeapp.generated.resources.edit
import cea_app.composeapp.generated.resources.status_loading
import kotlinx.coroutines.Job
import org.centrexcursionistalcoi.app.data.ImageFileContainer
import org.centrexcursionistalcoi.app.data.rememberImageFile
import org.centrexcursionistalcoi.app.nav.LocalTransitionContext
import org.centrexcursionistalcoi.app.ui.data.DialogContext
import org.centrexcursionistalcoi.app.ui.data.DialogContextImpl
import org.centrexcursionistalcoi.app.ui.data.IconAction
import org.centrexcursionistalcoi.app.ui.dialog.DeleteDialog
import org.centrexcursionistalcoi.app.ui.icons.materialsymbols.Add
import org.centrexcursionistalcoi.app.ui.icons.materialsymbols.Delete
import org.centrexcursionistalcoi.app.ui.icons.materialsymbols.MaterialSymbols
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

@OptIn(ExperimentalMaterial3Api::class, ExperimentalSharedTransitionApi::class)
@Composable
fun <T> ListCard(
    list: List<T>?,
    titleResource: StringResource,
    emptyTextResource: StringResource,
    displayName: (T) -> String,
    modifier: Modifier = Modifier,
    sharedContentStateKey: ((T) -> String)? = null,
    highlight: ((T) -> Boolean)? = null,
    onCreate: (() -> Unit)? = null,
    onEditRequested: ((T) -> Unit)? = null,
    onDelete: ((T) -> Job)? = null,
    actions: @Composable (T) -> List<IconAction> = { emptyList() },
    supportingContent: (@Composable (T) -> Unit)? = null,
    trailingContent: (@Composable RowScope.(T) -> Unit)? = null,
    showDetailsFor: T? = null,
    detailsDialogContent: (@Composable DialogContext.(T) -> Unit)? = null,
    fileContainerProvider: ((T) -> ImageFileContainer)? = null,
    onClick: ((T) -> Unit)? = null,
) {
    // Null when the screen is not shown by a Navigation 3 NavDisplay (calf-navigation has no shared elements)
    val transitionContext = LocalTransitionContext.current

    var deleting by remember { mutableStateOf<T?>(null) }
    if (onDelete != null) {
        deleting?.let { item ->
            DeleteDialog(
                item,
                { it.toString() },
                onDelete = { onDelete(item) }
            ) { deleting = null }
        }
    }

    var showingDetails by remember { mutableStateOf(showDetailsFor) }
    if (detailsDialogContent != null) showingDetails?.let { item ->
        AlertDialog(
            onDismissRequest = { showingDetails = null },
            dismissButton = if (onEditRequested != null) {
                {
                    TextButton(onClick = { onEditRequested(item) }) {
                        Text(stringResource(Res.string.edit))
                    }
                }
            } else null,
            confirmButton = {
                TextButton(onClick = { showingDetails = null }) {
                    Text(stringResource(Res.string.close))
                }
            },
            text = {
                Column(modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
                    val context = DialogContextImpl(this) { showingDetails = null }
                    context.detailsDialogContent(item)
                }
            }
        )
    }

    OutlinedCard(modifier) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(titleResource),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.weight(1f)
            )
            onCreate?.let { create ->
                IconButton(
                    onClick = create
                ) { Icon(MaterialSymbols.Add, stringResource(Res.string.create)) }
            }
        }
        if (list == null) {
            Text(stringResource(Res.string.status_loading), Modifier.padding(8.dp))
        } else if (list.isEmpty()) {
            Text(stringResource(emptyTextResource), Modifier.padding(8.dp))
        } else {
            for (item in list) {
                val shouldHighlight = highlight?.invoke(item) == true
                val containerColor by animateColorAsState(
                    targetValue = if (shouldHighlight) MaterialTheme.colorScheme.primary else Color.Unspecified
                )
                ListItem(
                    headlineContent = {
                        if (sharedContentStateKey != null && transitionContext != null) {
                            val (sharedTransitionScope, animatedContentScope) = transitionContext
                            with(sharedTransitionScope) {
                                Text(
                                    text = displayName(item),
                                    modifier = Modifier
                                        .sharedBounds(
                                            sharedContentState = sharedTransitionScope.rememberSharedContentState(sharedContentStateKey(item)),
                                            animatedVisibilityScope = animatedContentScope
                                        )
                                )
                            }
                        } else {
                            Text(displayName(item))
                        }
                    },
                    supportingContent = if (supportingContent != null) {
                        { supportingContent(item) }
                    } else null,
                    trailingContent = {
                        Row {
                            if (onDelete != null) {
                                IconButton(
                                    onClick = { deleting = item }
                                ) {
                                    Icon(MaterialSymbols.Delete, stringResource(Res.string.delete))
                                }
                            }
                            if (trailingContent != null) {
                                trailingContent(item)
                            }
                            actions(item).forEach { it.IconButton() }
                        }
                    },
                    leadingContent = if (item is ImageFileContainer || fileContainerProvider != null) {
                        {
                            val imageFile by ((item as? ImageFileContainer ?: fileContainerProvider!!.invoke(item)).rememberImageFile())
                            AsyncByteImage(
                                bytes = imageFile,
                                contentDescription = null,
                                modifier = Modifier.size(36.dp),
                            )
                        }
                    } else null,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(enabled = detailsDialogContent != null || onClick != null) {
                            if (onClick != null) {
                                onClick(item)
                            } else if (detailsDialogContent != null) {
                                showingDetails = item
                            }
                        },
                    colors = ListItemDefaults.colors(containerColor)
                )
            }
        }
    }
}
