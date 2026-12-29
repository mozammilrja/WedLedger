package com.wedledger.app.cloud

import android.app.Application
import androidx.compose.runtime.*
import com.wedledger.core.database.WedLedgerDatabase
import com.wedledger.core.designsystem.*
import com.wedledger.core.model.Lang
import com.wedledger.core.ui.*
import kotlinx.coroutines.CoroutineScope

fun startEdition(app: Application, db: WedLedgerDatabase, scope: CoroutineScope) = Unit

@Composable
fun AccountEntry(location: AccountLocation) {
    if (location != AccountLocation.SETTINGS) return
    var open by remember { mutableStateOf(false) }
    val title = if (LocalLang.current == Lang.HI) "स्थानीय प्रोफ़ाइल" else "Local profile"
    Panel { Line(title, icon = Sym.Person, arrow = true, onClick = { open = true }) }
    if (open) Sheet(title, { open = false }) { ProfilePanel() }
}
