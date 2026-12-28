package kz.aiu.dariq.profile

import kz.aiu.dariq.design.DariqGlyph
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.platform.testTag
import kz.aiu.dariq.ui.theme.DariqTheme
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import kz.aiu.dariq.data.DoseLog
import kz.aiu.dariq.data.Medicine
import kz.aiu.dariq.data.ScheduleRow
import kz.aiu.dariq.tr
import kz.aiu.dariq.R
import kz.aiu.dariq.design.ConfirmationDialog
import kz.aiu.dariq.design.DariqActionButton
import kz.aiu.dariq.design.DariqTopBar
import kz.aiu.dariq.design.EmptyState
import kz.aiu.dariq.design.Glyph
import kz.aiu.dariq.design.LoadingState
import kz.aiu.dariq.design.NoticeBanner
import kz.aiu.dariq.design.StateTone
import kz.aiu.dariq.ui.rememberUiFormats
import kz.aiu.dariq.design.heroBackground
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@Composable
fun ProfileScreen(vm: ProfileViewModel, saved: List<Medicine>, close: () -> Unit, openSettings: () -> Unit,
    openHistory: () -> Unit, language: String = "", theme: String = "", remindersAllowed: Boolean = true) {
    val state by vm.state.collectAsState()
    var mode by rememberSaveable { mutableStateOf("overview") }
    val user = state.user
    var savingVersion by remember { mutableStateOf<Long?>(null) }
    // Held only in memory: an unconfirmed admin edit is never written to the saved instance state.
    var pendingAdminSave by remember { mutableStateOf<PersonalProfile?>(null) }
    var pendingBlock by remember { mutableStateOf<AdminSummary?>(null) }
    LaunchedEffect(user?.version, state.selected?.version) {
        val previous = savingVersion
        if (previous != null && mode == "edit" && user != null && user.version > previous) {
            savingVersion = null
            mode = "overview"
        } else if (previous != null && mode == "adminEdit" && (state.selected?.version ?: 0) > previous) {
            savingVersion = null
            mode = "admin"
            vm.clearSelected()
            vm.listUsers()
        }
    }
    LaunchedEffect(user?.id) { if (user != null && mode in setOf("login", "register")) mode = "overview" }
    val formats = rememberUiFormats()
    val page = if (user == null) { if (mode == "register") "register" else "login" } else mode
    BackHandler(page != "overview" && user != null || page == "register") {
        if (page == "adminEdit") { savingVersion = null; vm.clearSelected(); mode = "admin" }
        else if (page == "audit") { vm.clearError(); mode = "admin" }
        else if (page == "admin" || page == "edit") { savingVersion = null; vm.clearError(); mode = "overview" }
        else mode = "login"
    }
    Column(Modifier.fillMaxSize().padding(horizontal = 18.dp)) {
        DariqTopBar(tr("Профиль"), onBack = {
            if (page == "adminEdit") { savingVersion = null; vm.clearSelected(); mode = "admin" }
            else if (page == "audit") { vm.clearError(); mode = "admin" }
            else if (page == "admin" || page == "edit") { savingVersion = null; vm.clearError(); mode = "overview" }
            else if (page == "register") mode = "login" else close()
        })
        if (state.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        // Server messages never contain the IIN or medical data; they are read out once as a live region.
        state.error?.let { message ->
            NoticeBanner(if (message == ProfileViewModel.BLOCKED_MESSAGE) stringResource(R.string.admin_blocked_login) else tr(message), Modifier.padding(vertical = 8.dp), Glyph.Alert, StateTone.Error,
                stringResource(if (page == "admin") R.string.design_retry else R.string.design_close),
                if (page == "admin") ({ vm.listUsers() }) else vm::clearError)
        }
        AnimatedContent(page, label = "profile page", transitionSpec = { fadeIn() togetherWith fadeOut() }) { screen ->
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)) {
                when (screen) {
                    "login", "register" -> AuthForm(screen == "register", state.busy,
                        switch = { vm.clearError(); mode = if (screen == "register") "login" else "register" }
                    ) { email, password, first, last ->
                        vm.authenticate(email, password, screen == "register", first, last)
                    }
                    "overview" -> if (user != null) {
                        val admin = user.role == "admin"
                        Row(Modifier.fillMaxWidth().heroBackground().padding(18.dp),
                            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                            Box(Modifier.size(60.dp).background(Color.White.copy(alpha = .18f), CircleShape),
                                contentAlignment = Alignment.Center) {
                                Text(user.profile.firstName.take(1) + user.profile.lastName.take(1),
                                    color = Color.White, style = MaterialTheme.typography.titleLarge)
                            }
                            Column(Modifier.weight(1f)) {
                                Text("${user.profile.firstName} ${user.profile.lastName}", color = DariqTheme.colors.onHero,
                                    style = MaterialTheme.typography.titleLarge)
                                Text(user.email, color = DariqTheme.colors.onHeroMuted, style = MaterialTheme.typography.bodyMedium)
                                Text(stringResource(if (admin) R.string.profile_role_admin else R.string.profile_role_user),
                                    color = DariqTheme.colors.onHeroMuted, style = MaterialTheme.typography.labelMedium)
                            }
                        }
                        OutlinedButton(onClick = { vm.clearError(); mode = "edit" }) { Text(tr("Редактировать профиль")) }
                        Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surface) {
                            Column {
                                SettingRow(stringResource(R.string.profile_row_language), "$language · $theme", openSettings)
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                SettingRow(stringResource(R.string.settings_reminders), stringResource(
                                    if (remindersAllowed) R.string.settings_notifications_on else R.string.settings_notifications_off), openSettings)
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                SettingRow(stringResource(R.string.profile_row_history), null, openHistory)
                            }
                        }
                        if (admin) Button(onClick = {
                            savingVersion = null; vm.clearSelected(); mode = "admin"; vm.listUsers()
                        }, modifier = Modifier.testTag("open-admin")) { Text(tr("Панель администратора")) }
                        TextButton(onClick = { vm.logout(); mode = "login" }, enabled = !state.busy) { Text(tr("Выйти")) }
                    }
                    "edit" -> if (user != null) ProfileEditor(user, false, saved.map { it.name }, state.busy) {
                        savingVersion = user.version; vm.save(it, false)
                    }
                    "admin" -> {
                        Text(tr("Пользователи"), style = MaterialTheme.typography.headlineSmall)
                        Text(tr("Просмотр и изменения записываются в журнал аудита."),
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = { vm.clearError(); mode = "audit"; vm.loadAudit() }, enabled = !state.busy,
                                modifier = Modifier.testTag("open-audit")) { Text(stringResource(R.string.admin_audit)) }
                            TextButton(onClick = { vm.listUsers() }, enabled = !state.busy) { Text(tr("Обновить")) }
                        }
                        if (state.admins.isEmpty() && state.busy) LoadingState(label = stringResource(R.string.profile_admin_loading))
                        else if (state.admins.isEmpty() && state.error == null) EmptyState(stringResource(R.string.profile_admin_empty), null,
                            glyph = Glyph.Search)
                        state.admins.forEach { entry ->
                            AdminUserCard(entry, state.busy,
                                open = { mode = "adminEdit"; vm.selectUser(entry.id) },
                                toggleBlock = { pendingBlock = entry })
                        }
                        if (state.hasMore) OutlinedButton(onClick = { vm.listUsers(false) }, enabled = !state.busy) {
                            Text(tr("Загрузить ещё"))
                        }
                        pendingBlock?.let { entry ->
                            val block = !entry.blocked
                            ConfirmationDialog(
                                stringResource(if (block) R.string.admin_block_title else R.string.admin_unblock_title),
                                stringResource(if (block) R.string.admin_block_text else R.string.admin_unblock_text, entry.email),
                                stringResource(if (block) R.string.admin_block else R.string.admin_unblock),
                                onConfirm = { pendingBlock = null; vm.setBlocked(entry.id, block) },
                                onDismiss = { pendingBlock = null }, destructive = block)
                        }
                    }
                    "audit" -> {
                        Text(stringResource(R.string.admin_audit), style = MaterialTheme.typography.headlineSmall)
                        Text(stringResource(R.string.admin_audit_hint), color = MaterialTheme.colorScheme.onSurfaceVariant)
                        if (state.audit.isEmpty() && state.busy) LoadingState()
                        else if (state.audit.isEmpty() && state.error == null) EmptyState(stringResource(R.string.admin_audit_empty), null,
                            glyph = Glyph.Clock)
                        state.audit.forEach { entry ->
                            Surface(Modifier.fillMaxWidth().testTag("audit-row"), shape = MaterialTheme.shapes.medium,
                                color = MaterialTheme.colorScheme.surface) {
                                Column(Modifier.padding(14.dp).semantics(mergeDescendants = true) { }) {
                                    Text(auditAction(entry.action), style = MaterialTheme.typography.titleSmall)
                                    Text("${entry.actorEmail} → ${entry.subjectEmail}", style = MaterialTheme.typography.bodySmall)
                                    Text(runCatching { formats.dateTime(Instant.parse(entry.createdAt)) }.getOrDefault(entry.createdAt),
                                        style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                        if (state.auditMore) OutlinedButton(onClick = { vm.loadAudit(false) }, enabled = !state.busy) {
                            Text(tr("Загрузить ещё"))
                        }
                    }
                    "adminEdit" -> state.selected?.let { subject ->
                        ProfileEditor(subject, true, emptyList(), state.busy) { pendingAdminSave = it }
                        pendingAdminSave?.let { draft ->
                            ConfirmationDialog(stringResource(R.string.profile_admin_confirm_title),
                                stringResource(R.string.profile_admin_confirm_text), stringResource(R.string.profile_admin_confirm),
                                onConfirm = { pendingAdminSave = null; savingVersion = subject.version; vm.save(draft, true) },
                                onDismiss = { pendingAdminSave = null }, destructive = false)
                        }
                        TextButton(onClick = { savingVersion = null; vm.clearSelected(); mode = "admin"; vm.listUsers() }) {
                            Text(tr("К списку пользователей"))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingRow(title: String, value: String?, open: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = open).heightIn(min = 56.dp).padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            if (value != null) Text(value, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        DariqGlyph(Glyph.ChevronRight, tint = MaterialTheme.colorScheme.onSurfaceVariant, size = 18.dp)
    }
}

/** A user in the admin list. Administrators cannot be blocked; the server refuses it as well. */
@Composable
internal fun AdminUserCard(entry: AdminSummary, busy: Boolean, open: () -> Unit, toggleBlock: () -> Unit) {
    Card(Modifier.fillMaxWidth().testTag("admin-user").clickable(enabled = !busy, onClick = open),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("${entry.firstName} ${entry.lastName}", style = MaterialTheme.typography.titleMedium)
            Text(entry.email, style = MaterialTheme.typography.bodySmall)
            Text(stringResource(if (entry.role == "admin") R.string.profile_role_admin else R.string.profile_role_user),
                style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (entry.blocked) Text(stringResource(R.string.admin_blocked), style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.error)
            if (entry.role != "admin") TextButton(onClick = toggleBlock, enabled = !busy,
                modifier = Modifier.testTag("toggle-block"), contentPadding = PaddingValues(0.dp)) {
                Text(stringResource(if (entry.blocked) R.string.admin_unblock else R.string.admin_block),
                    color = if (entry.blocked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error)
            }
        }
    }
}

@Composable
private fun auditAction(action: String): String = stringResource(when {
    action == "user.block.admin" -> R.string.audit_block
    action == "user.unblock.admin" -> R.string.audit_unblock
    action == "users.list.admin" -> R.string.audit_list
    action == "profile.read.admin" -> R.string.audit_read
    action == "profile.update.admin" -> R.string.audit_update_admin
    action == "profile.update.self" -> R.string.audit_update_self
    action.startsWith("sync.consent") -> R.string.audit_consent
    else -> R.string.audit_erase
})

@Composable
private fun AuthForm(register: Boolean, busy: Boolean, switch: () -> Unit,
    submit: (String, String, String, String) -> Unit) {
    var email by rememberSaveable { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var first by rememberSaveable { mutableStateOf("") }
    var last by rememberSaveable { mutableStateOf("") }
    Text(tr(if (register) "Регистрация" else "Вход в DariQ"), style = MaterialTheme.typography.headlineMedium,
        fontWeight = FontWeight.Bold)
    if (register) {
        Field(first, { first = it.take(80) }, "Имя")
        Field(last, { last = it.take(80) }, "Фамилия")
    }
    val emailIncomplete = email.isNotEmpty() && !email.contains("@")
    OutlinedTextField(email, { email = it.take(254) }, Modifier.fillMaxWidth(),
        label = { Text("Email") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
        isError = emailIncomplete,
        supportingText = if (emailIncomplete) { { Text(stringResource(R.string.profile_email_hint)) } } else null)
    // The password lives only in memory (remember, not rememberSaveable) and is cleared after submit.
    OutlinedTextField(password, { password = it.take(128) }, Modifier.fillMaxWidth(),
        label = { Text(tr("Пароль")) }, singleLine = true, visualTransformation = PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
        supportingText = if (register && password.length in 1..11) {
            { Text(stringResource(R.string.profile_password_count, password.length)) }
        } else null)
    if (register) Text(tr("Пароль должен содержать не менее 12 символов."), style = MaterialTheme.typography.bodySmall)
    DariqActionButton(tr(if (register) "Создать аккаунт" else "Войти"), {
        submit(email, password, first, last); password = ""
    }, Modifier.fillMaxWidth(), enabled = !busy && email.contains("@") && password.length >= 12 &&
        (!register || first.isNotBlank() && last.isNotBlank()), loading = busy)
    TextButton(onClick = switch, enabled = !busy) {
        Text(tr(if (register) "Уже есть аккаунт? Войти" else "Нет аккаунта? Регистрация"))
    }
}

@Composable
private fun Field(value: String, change: (String) -> Unit, label: String) {
    OutlinedTextField(value, change, Modifier.fillMaxWidth(), label = { Text(tr(label)) }, singleLine = true)
}

@Composable
private fun ProfileEditor(user: ProfileUser, admin: Boolean, saved: List<String>, busy: Boolean,
    submit: (PersonalProfile) -> Unit) {
    val original = user.profile
    var first by remember(user.id,user.version) { mutableStateOf(original.firstName) }
    var last by remember(user.id,user.version) { mutableStateOf(original.lastName) }
    var iin by remember(user.id,user.version) { mutableStateOf(original.iin) }
    var medicines by remember(user.id,user.version) { mutableStateOf(original.medicines.joinToString(", ")) }
    var conditions by remember(user.id,user.version) { mutableStateOf(original.conditions.joinToString(", ")) }
    var share by remember(user.id,user.version) { mutableStateOf(original.shareHealth) }
    Text(tr(if (admin) "Редактирование пользователя" else "Редактировать профиль"),
        style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
    Text(user.email, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Field(first, { first = it.take(80) }, "Имя")
    Field(last, { last = it.take(80) }, "Фамилия")
    if (!admin) {
        Row(Modifier.fillMaxWidth().clickable { share = !share }, verticalAlignment = Alignment.CenterVertically) {
            Checkbox(share, onCheckedChange = { share = it })
            Text(tr("Разрешаю хранить и показывать администратору ИИН и медицинские данные."))
        }
        Text(tr("При отключении согласия эти данные будут удалены при сохранении."),
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    AnimatedVisibility(share, enter = expandVertically() + fadeIn(),
        exit = shrinkVertically() + fadeOut()) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlinedTextField(iin, { iin = it.filter(Char::isDigit).take(12) }, Modifier.fillMaxWidth(),
                label = { Text(tr("ИИН (необязательно)")) }, singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                visualTransformation = PasswordVisualTransformation())
            Field(medicines, { medicines = it.take(4000) }, "Препараты через запятую")
            if (!admin && saved.isNotEmpty()) TextButton(onClick = {
                medicines = (medicines.split(",") + saved).map(String::trim).filter(String::isNotEmpty).distinct().joinToString(", ")
            }) { Text(tr("Добавить из моих препаратов")) }
            Field(conditions, { conditions = it.take(4000) }, "Диагнозы со слов пользователя")
            Text(tr("Укажите только сведения, которыми хотите поделиться. DariQ не ставит диагнозы."),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
    val valid = first.isNotBlank() && last.isNotBlank() && (!share || iin.isEmpty() || iin.length == 12)
    DariqActionButton(tr("Сохранить изменения"), {
        fun split(s: String) = s.split(",").map(String::trim).filter(String::isNotEmpty)
        submit(PersonalProfile(first,last,if (share) iin else "",if (share) split(medicines) else emptyList(),
            if (share) split(conditions) else emptyList(),share))
    }, Modifier.fillMaxWidth(), enabled = valid && !busy, loading = busy)
}
