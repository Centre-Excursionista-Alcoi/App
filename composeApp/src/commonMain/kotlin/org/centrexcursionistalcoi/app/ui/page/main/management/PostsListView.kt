package org.centrexcursionistalcoi.app.ui.page.main.management

import org.centrexcursionistalcoi.app.ui.reusable.form.AppTextField
import com.mohamedrejeb.calf.ui.gesture.adaptiveClickable
import org.centrexcursionistalcoi.app.ui.reusable.buttons.AppButton
import org.centrexcursionistalcoi.app.ui.reusable.buttons.AppOutlinedButton
import org.centrexcursionistalcoi.app.ui.icons.AppIcon
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import cea_app.composeapp.generated.resources.Res
import cea_app.composeapp.generated.resources.management_no_posts
import cea_app.composeapp.generated.resources.management_post_create
import cea_app.composeapp.generated.resources.post_by
import cea_app.composeapp.generated.resources.post_department
import cea_app.composeapp.generated.resources.post_department_generic
import cea_app.composeapp.generated.resources.post_link
import cea_app.composeapp.generated.resources.post_title
import cea_app.composeapp.generated.resources.post_upload_images
import cea_app.composeapp.generated.resources.submit
import coil3.compose.AsyncImage
import com.mikepenz.markdown.m3.Markdown
import com.mikepenz.markdown.model.markdownAnnotator
import com.mikepenz.markdown.model.markdownAnnotatorConfig
import com.mohamedrejeb.richeditor.model.RichTextState
import com.mohamedrejeb.richeditor.model.rememberRichTextState
import com.mohamedrejeb.richeditor.ui.material3.OutlinedRichTextEditor
import io.github.vinceglb.filekit.PlatformFile
import io.github.vinceglb.filekit.dialogs.FileKitMode
import io.github.vinceglb.filekit.dialogs.FileKitType
import io.github.vinceglb.filekit.dialogs.compose.rememberFilePickerLauncher
import kotlinx.coroutines.Job
import org.centrexcursionistalcoi.app.data.Department
import org.centrexcursionistalcoi.app.data.Department.Companion.departmentsWithRole
import org.centrexcursionistalcoi.app.data.DepartmentRole
import org.centrexcursionistalcoi.app.data.ReferencedPost
import org.centrexcursionistalcoi.app.data.localizedDate
import org.centrexcursionistalcoi.app.process.Progress
import org.centrexcursionistalcoi.app.process.ProgressNotifier
import org.centrexcursionistalcoi.app.response.ProfileResponse
import org.centrexcursionistalcoi.app.ui.icons.materialsymbols.AttachFile
import org.centrexcursionistalcoi.app.ui.icons.materialsymbols.Link
import org.centrexcursionistalcoi.app.ui.icons.materialsymbols.MaterialSymbols
import org.centrexcursionistalcoi.app.ui.reusable.DropdownField
import org.centrexcursionistalcoi.app.ui.reusable.LinearLoadingIndicator
import org.centrexcursionistalcoi.app.ui.reusable.LoadingBox
import org.centrexcursionistalcoi.app.ui.reusable.editor.RichTextStyleRow
import org.centrexcursionistalcoi.app.ui.utils.optional
import org.centrexcursionistalcoi.app.viewmodel.management.PostsManagementViewModel
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel
import kotlin.uuid.Uuid

// Sizes of the server's columns (Posts table): a longer value is rejected as a malformed request
private const val POST_TITLE_MAX_LENGTH = 255
private const val POST_LINK_MAX_LENGTH = 512

@Composable
fun PostsListView(model: PostsManagementViewModel = koinViewModel()) {
    val profile by model.profile.collectAsState()
    val posts by model.posts.collectAsState()
    val departments by model.departments.collectAsState()

    val profileValue = profile
    if (profileValue == null) {
        LoadingBox()
        return
    }

    PostsListView(
        profile = profileValue,
        posts = posts,
        departments = departments,
        onCreate = model::createPost,
        onUpdate = model::updatePost,
        onDelete = model::delete,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PostsListView(
    profile: ProfileResponse,
    posts: List<ReferencedPost>?,
    departments: List<Department>?,
    onCreate: (title: String, department: Department?, content: RichTextState, link: String, files: List<PlatformFile>, progressNotifier: ProgressNotifier) -> Job,
    onUpdate: (postId: Uuid, title: String?, department: Department?, content: RichTextState?, link: String?, removedFiles: List<Uuid>, files: List<PlatformFile>, progressNotifier: ProgressNotifier) -> Job,
    onDelete: (ReferencedPost) -> Job,
) {
    // Mirrors the server's CONTENT_MANAGER check for posts: creating/editing a post scoped to a department
    // requires that role there (or global admin); a post with no department (public/global) requires admin.
    val managedDepartments = remember(profile, departments) {
        departments.orEmpty().departmentsWithRole(profile, DepartmentRole.CONTENT_MANAGER)
    }
    val departmentOptions = if (profile.isAdmin) departments.orEmpty() else managedDepartments
    val canCreate = profile.isAdmin || managedDepartments.isNotEmpty()

    ListView(
        items = posts,
        itemIdProvider = { it.id },
        itemDisplayName = { it.title },
        itemSupportingContent = { Text(it.localizedDate()) },
        emptyItemsText = stringResource(Res.string.management_no_posts),
        isCreatingSupported = canCreate,
        createTitle = stringResource(Res.string.management_post_create),
        onDeleteRequest = onDelete,
        canModify = { post ->
            profile.isAdmin || post.department?.let { d -> managedDepartments.any { it.id == d.id } } == true
        },
        editItemContent = { post ->
            var isLoading by remember { mutableStateOf(false) }
            var progress by remember { mutableStateOf<Progress?>(null) }

            var title by remember { mutableStateOf(post?.title ?: "") }
            // For a non-admin creating a new post, default to their (only allowed) department instead of
            // leaving it at "no department" -- global/public posts require admin.
            var department by remember { mutableStateOf(post?.department ?: managedDepartments.firstOrNull().takeIf { !profile.isAdmin }) }
            val content = rememberRichTextState()
            var link by remember { mutableStateOf(post?.link ?: "") }
            var removedFiles by remember { mutableStateOf(emptyList<Uuid>()) }
            var newFiles by remember { mutableStateOf(listOf<PlatformFile>()) }

            LaunchedEffect(post) {
                if (post != null) {
                    content.setMarkdown(post.content)
                }
            }

            val isDirty =
                post == null || title != post.title || department?.id != post.department?.id || content.toMarkdown() != post.content || link != post.link || removedFiles.isNotEmpty() || newFiles.isNotEmpty()

            AppTextField(
                value = title,
                onValueChange = { title = it.take(POST_TITLE_MAX_LENGTH) },
                label = { Text(stringResource(Res.string.post_title)) },
                supportingText = { Text("${title.length}/$POST_TITLE_MAX_LENGTH") },
                modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)
            )
            DropdownField(
                value = department,
                onValueChange = { department = it },
                options = departmentOptions,
                label = stringResource(Res.string.post_department).optional(),
                modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                itemToString = { it?.displayName ?: stringResource(Res.string.post_department_generic) },
                // Only a global admin may leave a post without a department (public/global content).
                allowNull = profile.isAdmin,
            )

            AppTextField(
                value = link,
                onValueChange = { link = it.take(POST_LINK_MAX_LENGTH) },
                label = { Text(stringResource(Res.string.post_link)) },
                placeholder = { Text("https://...") },
                modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
            )

            RichTextStyleRow(
                modifier = Modifier.fillMaxWidth(),
                state = content,
                enabled = !isLoading,
            )
            OutlinedRichTextEditor(
                state = content,
                modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp),
                enabled = !isLoading,
            )

            val filePicker = rememberFilePickerLauncher(FileKitType.Image, FileKitMode.Multiple()) { pickedFiles ->
                if (pickedFiles.isNullOrEmpty()) return@rememberFilePickerLauncher
                newFiles += pickedFiles
            }
            AppOutlinedButton(
                enabled = !isLoading,
                onClick = { filePicker.launch() },
            ) {
                AppIcon(MaterialSymbols.AttachFile, stringResource(Res.string.post_upload_images))
                Spacer(Modifier.width(8.dp))
                Text(stringResource(Res.string.post_upload_images))
            }
            if (newFiles.isNotEmpty()) {
                LazyRow(modifier = Modifier.fillMaxWidth().height(300.dp)) {
                    items(newFiles) { file ->
                        AsyncImage(
                            model = file,
                            contentDescription = null,
                            modifier = Modifier.fillMaxHeight()
                        )
                    }
                }
            }

            Spacer(Modifier.height(64.dp))

            LinearLoadingIndicator(progress)

            AppButton(
                enabled = !isLoading && isDirty,
                modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp),
                onClick = {
                    isLoading = true
                    val job = if (post == null) {
                        onCreate(title, department, content, link, newFiles, ProgressNotifier { progress = it })
                    } else {
                        onUpdate(
                            post.id,
                            title.takeIf { it != post.title },
                            department.takeIf { it?.id != post.department?.id },
                            content.takeIf { it.toMarkdown() != post.content },
                            link.takeIf { it != post.link },
                            removedFiles,
                            newFiles,
                            ProgressNotifier { progress = it }
                        )
                    }
                    job.invokeOnCompletion {
                        isLoading = false
                        finishEdit()
                    }
                }
            ) {
                Text(stringResource(Res.string.submit))
            }
        },
    ) { post ->
        val uriHandler = LocalUriHandler.current

        Text(
            text = post.title,
            style = MaterialTheme.typography.titleLarge,
        )
        Row {
            Text(
                text = stringResource(Res.string.post_by, post.department?.displayName ?: stringResource(Res.string.post_department_generic)),
            )
            Text(" - ")
            Text(
                text = post.localizedDate(),
            )
        }
        post.link?.let { link ->
            Row(
                modifier = Modifier.adaptiveClickable { uriHandler.openUri(link) },
                verticalAlignment = Alignment.CenterVertically
            ) {
                AppIcon(MaterialSymbols.Link, null, tint = Color(0xff267ae8))
                Spacer(Modifier.width(8.dp))
                Text(
                    text = link,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.labelLarge.copy(color = Color(0xff267ae8), textDecoration = TextDecoration.Underline)
                )
            }
        }

        Markdown(
            content = post.content,
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
            // A single line break starts a new line, as users expect, instead of being joined with a space
            annotator = remember { markdownAnnotator(config = markdownAnnotatorConfig(eolAsNewLine = true)) },
        )
    }
}
