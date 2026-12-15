package org.centrexcursionistalcoi.app.ui.page.main.home

import org.centrexcursionistalcoi.app.ui.icons.AppIcon
import com.mohamedrejeb.calf.ui.button.AdaptiveIconButton
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import cea_app.composeapp.generated.resources.Res
import cea_app.composeapp.generated.resources.management_department_join_request
import cea_app.composeapp.generated.resources.management_department_join_request_approve
import cea_app.composeapp.generated.resources.management_department_join_request_deny
import kotlinx.coroutines.Job
import org.centrexcursionistalcoi.app.data.Department
import org.centrexcursionistalcoi.app.data.UserData
import org.centrexcursionistalcoi.app.ui.icons.materialsymbols.Check
import org.centrexcursionistalcoi.app.ui.icons.materialsymbols.Close
import org.centrexcursionistalcoi.app.ui.icons.materialsymbols.MaterialSymbols
import org.jetbrains.compose.resources.stringResource

@Composable
fun DepartmentPendingJoinRequest(
    userData: UserData,
    department: Department,
    onApprove: () -> Job,
    onDeny: () -> Job,
) {
    var isLoading by remember { mutableStateOf(false) }

    OutlinedCard(modifier = Modifier.fillMaxWidth()) {
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = userData.fullName,
                    modifier = Modifier.padding(start = 8.dp, top = 8.dp),
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = stringResource(Res.string.management_department_join_request),
                    modifier = Modifier.padding(start = 8.dp),
                )
                Text(
                    text = department.displayName,
                    modifier = Modifier.padding(start = 8.dp, bottom = 8.dp),
                    fontWeight = FontWeight.Bold,
                )
            }
            AdaptiveIconButton(
                enabled = !isLoading,
                onClick = {
                    isLoading = true
                    onDeny().invokeOnCompletion { isLoading = false }
                }
            ) {
                AppIcon(
                    MaterialSymbols.Close,
                    stringResource(Res.string.management_department_join_request_deny),
                    tint = Color(0xFFE32C2C),
                )
            }
            AdaptiveIconButton(
                enabled = !isLoading,
                onClick = {
                    isLoading = true
                    onApprove().invokeOnCompletion { isLoading = false }
                }
            ) {
                AppIcon(
                    MaterialSymbols.Check,
                    stringResource(Res.string.management_department_join_request_approve),
                    tint = Color(0xff4caf50),
                )
            }
        }
    }
}
