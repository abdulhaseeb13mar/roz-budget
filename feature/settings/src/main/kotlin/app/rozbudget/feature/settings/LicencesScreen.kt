package app.rozbudget.feature.settings

import android.content.Intent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import app.rozbudget.core.designsystem.icon.RozBudgetIcon
import app.rozbudget.core.domain.diagnostics.OpenSourceLibrary
import app.rozbudget.core.domain.diagnostics.OpenSourceLicences
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

@HiltViewModel
class LicencesViewModel @Inject constructor(licences: OpenSourceLicences) : ViewModel() {
    /** Null while loading. */
    val libraries: StateFlow<ImmutableList<OpenSourceLibrary>?> = flow { emit(licences.libraries().toImmutableList()) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)
}

@Composable
fun LicencesRoute(onBack: () -> Unit, viewModel: LicencesViewModel = hiltViewModel()) {
    val libraries by viewModel.libraries.collectAsStateWithLifecycle()
    val context = LocalContext.current
    LicencesScreen(libraries, onBack, onOpen = { url -> runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, url.toUri())) } })
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LicencesScreen(libraries: ImmutableList<OpenSourceLibrary>?, onBack: () -> Unit, onOpen: (String) -> Unit, modifier: Modifier = Modifier) {
    Scaffold(
        modifier = modifier,
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text("Open-source licences") },
                navigationIcon = { IconButton(onClick = onBack) { RozBudgetIcon("arrow_back", contentDescription = "Back") } },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
    ) { padding ->
        if (libraries == null) {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            return@Scaffold
        }
        LazyColumn(Modifier.fillMaxSize().padding(padding)) {
            item {
                Text(
                    "Roz Budget is built with these ${libraries.size} open-source libraries. Thank you to their authors.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(16.dp),
                )
            }
            items(libraries, key = { it.name + it.version }) { lib ->
                val site = lib.website
                Column(
                    Modifier.fillMaxWidth().heightIn(min = 56.dp)
                        .let { if (site != null) it.clickable(role = Role.Button, onClickLabel = "Open website") { onOpen(site) } else it }
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                ) {
                    Text(lib.name, style = MaterialTheme.typography.bodyLarge)
                    Text(
                        listOfNotNull(lib.version, lib.licences.joinToString().ifEmpty { null }).joinToString(" · "),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}
