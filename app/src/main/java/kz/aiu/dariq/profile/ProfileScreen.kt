package kz.aiu.dariq.profile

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
import kz.aiu.dariq.design.BrandGradient
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@Composable
fun ProfileScreen(vm: ProfileViewModel, saved: List<Medicine>, schedules: List<ScheduleRow>, logs: List<DoseLog>,
    close: () -> Unit, openSearch: () -> Unit, openSchedule: () -> Unit) {
    val state by vm.state.collectAsState()
    var mode by rememberSaveable { mutableStateOf("overview") }
    val user = state.user
    var savingVersion by remember { mutableStateOf<Long?>(null) }
    // Held only in memory: an unconfirmed admin edit is never written to the saved instance state.
    var pendingAdminSave by remember { mutableStateOf<PersonalProfile?>(null) }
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
        else if (page == "admin" || page == "edit") { savingVersion = null; vm.clearError(); mode = "overview" }
        else mode = "login"
    }
    Column(Modifier.fillMaxSize().padding(horizontal = 18.dp)) {
        DariqTopBar(tr("Профиль"), onBack = {
            if (page == "adminEdit") { savingVersion = null; vm.clearSelected(); mode = "admin" }
            else if (page == "admin" || page == "edit") { savingVersion = null; vm.clearError(); mode = "overview" }
            else if (page == "register") mode = "login" else close()
        })
        if (state.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        // Server messages never contain the IIN or medical data; they are read out once as a live region.
        state.error?.let { message ->
            NoticeBanner(tr(message), Modifier.padding(vertical = 8.dp), Glyph.Alert, StateTone.Error,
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
                        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp))
                            .background(BrandGradient).padding(18.dp),
                            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Box(Modifier.size(56.dp).background(Color.White.copy(alpha = .18f), CircleShape),
                                contentAlignment = Alignment.Center) {
                                Text(user.profile.firstName.take(1) + user.profile.lastName.take(1),
                                    color = Color.White, style = MaterialTheme.typography.titleLarge)
                            }
                            Column(Modifier.weight(1f)) {
                                Text("${user.profile.firstName} ${user.profile.lastName}", color = Color.White,
                                    style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                                Text(user.email, color = Color(0xFFE4F2FF), style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                        OutlinedButton(onClick = { vm.clearError(); mode = "edit" }) { Text(tr("Редактировать профиль")) }
                        Text(tr("Сегодня"), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                        // Weekdays and start/end dates decide the next intake, not only the time of day.
                        val now = Instant.now()
                        val upcoming = schedules.mapNotNull { row ->
                            kz.aiu.dariq.domain.OccurrenceCalculator.next(row.schedule.rule(), now)?.let { row to it }
                        }.minByOrNull { it.second }
                        val next = upcoming?.first
                        if (next == null) {
                            Text(tr("Выберите препарат и подтвердите расписание, чтобы увидеть личный график."))
                            Button(onClick = openSearch) { Text(tr("Найти препарат")) }
                        } else {
                            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
                                shape = RoundedCornerShape(22.dp)) {
                                Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(tr("Следующий приём"), style = MaterialTheme.typography.labelLarge)
                                    val at = upcoming!!.second.toEpochMilli()
                                    Text(formats.time(Instant.ofEpochMilli(at)),
                                        style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Bold)
                                    Text(next.medicineName, style = MaterialTheme.typography.titleLarge)
                                    Text(next.schedule.dosage)
                                }
                            }
                            OutlinedButton(onClick = openSchedule) { Text(tr("Открыть график")) }
                        }
                        WeeklyActivity(logs)
                        if (user.role == "admin") Button(onClick = {
                            savingVersion = null; vm.clearSelected(); mode = "admin"; vm.listUsers()
                        }) { Text(tr("Панель администратора")) }
                        TextButton(onClick = { vm.logout(); mode = "login" }, enabled = !state.busy) { Text(tr("Выйти")) }
                    }
                    "edit" -> if (user != null) ProfileEditor(user, false, saved.map { it.name }, state.busy) {
                        savingVersion = user.version; vm.save(it, false)
                    }
                    "admin" -> {
                        Text(tr("Пользователи"), style = MaterialTheme.typography.headlineSmall)
                        Text(tr("Просмотр и изменения записываются в журнал аудита."),
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                        TextButton(onClick = { vm.listUsers() }, enabled = !state.busy) { Text(tr("Обновить")) }
                        if (state.admins.isEmpty() && state.busy) LoadingState(label = stringResource(R.string.profile_admin_loading))
                        else if (state.admins.isEmpty() && state.error == null) EmptyState(stringResource(R.string.profile_admin_empty), null,
                            glyph = Glyph.Search)
                        state.admins.forEach { entry ->
                            Card(Modifier.fillMaxWidth().clickable(enabled = !state.busy) {
                                mode = "adminEdit"; vm.selectUser(entry.id)
                            }) {
                                Column(Modifier.padding(16.dp)) {
                                    Text("${entry.firstName} ${entry.lastName}", style = MaterialTheme.typography.titleMedium)
                                    Text(entry.email, style = MaterialTheme.typography.bodySmall)
                                }
                            }
                        }
                        if (state.hasMore) OutlinedButton(onClick = { vm.listUsers(false) }, enabled = !state.busy) {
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

/** Counts recorded doses without inferring adherence from incomplete history. */
@Composable
private fun WeeklyActivity(logs: List<DoseLog>) {
    val today = LocalDate.now()
    val days = (6 downTo 0).map { today.minusDays(it.toLong()) }
    val zone = ZoneId.systemDefault()
    val counts = days.map { day ->
        logs.count { Instant.ofEpochMilli(it.scheduledAt).atZone(zone).toLocalDate() == day }
    }
    val max = (counts.maxOrNull() ?: 0).coerceAtLeast(1)
    val weekday = DateTimeFormatter.ofPattern("EEE", LocalConfiguration.current.locales[0])
    val fullWeekday = DateTimeFormatter.ofPattern("EEEE, d MMMM", LocalConfiguration.current.locales[0])
    Card(shape = RoundedCornerShape(22.dp)) {
        Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(tr("Отметки за 7 дней"), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
            Text(tr("Количество записей о приёме"), style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom) {
                days.forEachIndexed { index, day ->
                    val description = pluralStringResource(R.plurals.profile_day_desc, counts[index], day.format(fullWeekday), counts[index])
                    Column(Modifier.clearAndSetSemantics { contentDescription = description },
                        horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(counts[index].toString(), style = MaterialTheme.typography.labelSmall)
                        val barHeight by animateDpAsState((4 + 52 * counts[index] / max).dp, tween(450), label = "record count")
                        Box(Modifier.height(64.dp), contentAlignment = Alignment.BottomCenter) {
                            Box(Modifier.width(22.dp).height(barHeight)
                                .background(if (counts[index] > 0) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(8.dp)))
                        }
                        Text(day.format(weekday), style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }
    }
}
